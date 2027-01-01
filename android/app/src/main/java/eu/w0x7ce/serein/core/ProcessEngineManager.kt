package eu.w0x7ce.serein.core

import android.content.Context
import android.net.LocalSocket
import android.net.LocalSocketAddress
import android.os.ParcelFileDescriptor
import android.util.Log
import eu.w0x7ce.serein.model.NodeConfig
import eu.w0x7ce.serein.model.ProtocolType
import eu.w0x7ce.serein.model.RoutingRule
import eu.w0x7ce.serein.model.SereinSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import java.io.File
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.ConcurrentHashMap

data class EngineProcessHandle(
    val engineId: String,
    val localPort: Int,
    val binaryPath: String?,
    val isNativeProcess: Boolean,
    val startedAtMs: Long
)

/**
 * Manages L5 pluggable protocol engines (`libengine_*.so` inside `nativeLibraryDir`) with:
 * - Zero Dynamic Code Loading (Google Play compliant W^X execution from `nativeLibraryDir`)
 * - Dynamic ephemeral loopback SOCKS5 port allocation
 * - 200 ms Watchdog coroutine auto-restart on unexpected OEM process termination
 * - Strict 0 MB idle guarantee (zero processes spawned until explicitly needed)
 */
class ProcessEngineManager(private val context: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val handles = ConcurrentHashMap<String, EngineProcessHandle>()
    private val processes = ConcurrentHashMap<String, Process>()
    private val logDrainers = ConcurrentHashMap<String, Job>()
    private val watchdogs = ConcurrentHashMap<String, Job>()
    private val stoppingEngines = ConcurrentHashMap.newKeySet<String>()

    val goCoreBridge: GoCoreBridgeAdapter = GoCoreBridgeAdapter()

    fun allocateFreeLoopbackPort(): Int {
        return ServerSocket(0, 1, InetAddress.getLoopbackAddress()).use { socket ->
            socket.reuseAddress = true
            socket.localPort
        }
    }

    fun binaryFileFor(engineId: String): File {
        val libDir = File(context.applicationInfo.nativeLibraryDir)
        val normalized = engineId
            .lowercase()
            .removePrefix("engine-")
            .replace('-', '_')
        val fileName = "libengine_${normalized}.so"
        return File(libDir, fileName)
    }

    fun isEngineBinaryAvailable(engineId: String): Boolean {
        if (engineId == "core-singbox") {
            return goCoreBridge.isAvailable() || File(context.applicationInfo.nativeLibraryDir, "libengine_singbox.so").exists()
        }
        val file = binaryFileFor(engineId)
        return file.exists() && file.canExecute()
    }

    fun listBundledEngineBinaries(): List<String> {
        val libDir = File(context.applicationInfo.nativeLibraryDir)
        return libDir.listFiles()
            ?.filter { it.isFile && it.name.startsWith("libengine_") && it.name.endsWith(".so") }
            ?.map { it.name }
            ?.sorted()
            ?: emptyList()
    }

    fun activeEngineIds(): Set<String> = handles.keys.toSet()

    fun getHandle(engineId: String): EngineProcessHandle? = handles[engineId]

    fun startEngine(
        engineId: String,
        node: NodeConfig,
        watchdogEnabled: Boolean = true,
        onRestarted: (Int) -> Unit = {}
    ): EngineProcessHandle {
        stopEngine(engineId)
        stoppingEngines.remove(engineId)

        val port = allocateFreeLoopbackPort()
        val configFile = writeEngineConfig(engineId, node, port)
        val binary = if (engineId == "core-singbox" && !goCoreBridge.isAvailable()) {
            File(context.applicationInfo.nativeLibraryDir, "libengine_singbox.so")
        } else {
            binaryFileFor(engineId)
        }

        if (binary.exists() && binary.canExecute() && (engineId != "core-singbox" || !goCoreBridge.isAvailable())) {
            val process = spawnSidecarProcess(engineId, binary, node, configFile, port)
            processes[engineId] = process
            attachProcessLogDrainer(engineId, process)
            val handle = EngineProcessHandle(
                engineId = engineId,
                localPort = port,
                binaryPath = binary.absolutePath,
                isNativeProcess = true,
                startedAtMs = System.currentTimeMillis()
            )
            handles[engineId] = handle

            if (watchdogEnabled) {
                launchWatchdog(engineId, binary, node, configFile, port, onRestarted)
            }
            return handle
        }

        // In-process engine or sidecar binary not yet bundled in debug APK:
        // register clean logical handle so orchestrator & VPN lifecycle stay deterministic.
        val handle = EngineProcessHandle(
            engineId = engineId,
            localPort = port,
            binaryPath = binary.takeIf { it.exists() }?.absolutePath,
            isNativeProcess = false,
            startedAtMs = System.currentTimeMillis()
        )
        handles[engineId] = handle
        return handle
    }

    fun stopEngine(engineId: String) {
        stoppingEngines.add(engineId)
        watchdogs.remove(engineId)?.cancel()
        logDrainers.remove(engineId)?.cancel()
        processes.remove(engineId)?.let { proc ->
            runCatching {
                proc.destroy()
                if (proc.isAlive) {
                    proc.destroyForcibly()
                }
            }
        }
        handles.remove(engineId)
    }

    fun stopAll() {
        val ids = (handles.keys + processes.keys + watchdogs.keys).toSet()
        ids.forEach { stopEngine(it) }
        stopTun2SocksBridge()
        goCoreBridge.stopCore()
    }

    fun isTunBridgeAvailable(): Boolean {
        val binary = File(context.applicationInfo.nativeLibraryDir, "libengine_tun2socks.so")
        return binary.exists() && binary.canExecute()
    }

    suspend fun waitForLocalPortReady(port: Int, timeoutMs: Long = 3500L): Boolean {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            val ok = runCatching {
                Socket().use { socket ->
                    socket.connect(InetSocketAddress("127.0.0.1", port), 150)
                }
                true
            }.getOrDefault(false)
            if (ok) return true
            delay(60L)
        }
        return false
    }

    /**
     * Spawns the pure-Go `libengine_tun2socks.so` (`sing-tun` + gVisor) bridge and hands off
     * Android's real `VpnService.establish()` TUN file descriptor over a Unix domain socket
     * using `SCM_RIGHTS` (`android.net.LocalSocket`).
     *
     * Returns `true` only after the gVisor stack confirms live startup with an `'K'` ACK byte.
     */
    fun startTun2SocksBridge(
        tunPfd: ParcelFileDescriptor,
        socksPort: Int,
        mtu: Int,
        ipv4Cidr: String,
        ipv6Cidr: String? = null,
        metaPort: Int = 9100
    ): Boolean {
        val binary = File(context.applicationInfo.nativeLibraryDir, "libengine_tun2socks.so")
        if (!binary.exists() || !binary.canExecute()) return false

        stopTun2SocksBridge()
        stoppingEngines.remove(TUN2SOCKS_ENGINE_ID)

        val dir = File(context.noBackupFilesDir, "engines").apply { mkdirs() }
        val sockFile = File(dir, "tun.sock")
        runCatching { sockFile.delete() }

        val cmd = buildList {
            add(binary.absolutePath)
            add("--sock"); add(sockFile.absolutePath)
            add("--proxy"); add("127.0.0.1:$socksPort")
            if (metaPort in 1..65535) {
                add("--meta"); add("127.0.0.1:$metaPort")
            }
            add("--mtu"); add(mtu.toString())
            add("--ipv4"); add(ipv4Cidr)
            if (!ipv6Cidr.isNullOrBlank()) {
                add("--ipv6"); add(ipv6Cidr)
            }
        }

        val proc = runCatching {
            ProcessBuilder(cmd)
                .directory(dir)
                .redirectErrorStream(true)
                .start()
        }.getOrNull() ?: return false
        processes[TUN2SOCKS_ENGINE_ID] = proc
        attachProcessLogDrainer(TUN2SOCKS_ENGINE_ID, proc)

        val deadline = System.currentTimeMillis() + 3000L
        while (!sockFile.exists() && System.currentTimeMillis() < deadline) {
            if (!proc.isAlive) {
                Thread.sleep(60L)
                val log = runCatching { engineLogFile(TUN2SOCKS_ENGINE_ID).readText().takeLast(400) }.getOrDefault("")
                Log.w(TAG, "tun2socks exited before socket ready: $log")
                stopTun2SocksBridge()
                return false
            }
            Thread.sleep(40L)
        }
        if (!sockFile.exists()) {
            Log.w(TAG, "tun2socks socket did not appear in time")
            stopTun2SocksBridge()
            return false
        }

        val ackOk = runCatching {
            val address = LocalSocketAddress(sockFile.absolutePath, LocalSocketAddress.Namespace.FILESYSTEM)
            var connectedSocket: LocalSocket? = null
            var lastConnectErr: Throwable? = null
            for (attempt in 1..12) {
                val candidate = LocalSocket(LocalSocket.SOCKET_STREAM)
                try {
                    candidate.connect(address)
                    connectedSocket = candidate
                    break
                } catch (err: Throwable) {
                    lastConnectErr = err
                    runCatching { candidate.close() }
                    if (attempt < 12) Thread.sleep(50L)
                }
            }
            val localSocket = connectedSocket ?: throw (lastConnectErr ?: IllegalStateException("LocalSocket connect failed"))
            localSocket.use { socket ->
                socket.soTimeout = 3500
                socket.setFileDescriptorsForSend(arrayOf(tunPfd.fileDescriptor))
                socket.outputStream.write(byteArrayOf(1))
                socket.outputStream.flush()
                val ack = socket.inputStream.read()
                if (ack == 'K'.code) {
                    true
                } else {
                    val buf = ByteArray(512)
                    val extraLen = runCatching { socket.inputStream.read(buf) }.getOrDefault(-1)
                    val detail = if (extraLen > 0) String(buf, 0, extraLen).trim() else "no detail"
                    val msg = "tun2socks rejected tunFd (ack=$ack): $detail"
                    Log.w(TAG, msg)
                    appendEngineLog(TUN2SOCKS_ENGINE_ID, msg)
                    false
                }
            }
        }.onFailure { err ->
            val msg = "Failed to hand off tunFd to tun2socks: ${err.message}"
            Log.w(TAG, msg, err)
            appendEngineLog(TUN2SOCKS_ENGINE_ID, msg)
        }.getOrDefault(false)

        if (!ackOk || !proc.isAlive) {
            stopTun2SocksBridge()
            return false
        }

        handles[TUN2SOCKS_ENGINE_ID] = EngineProcessHandle(
            engineId = TUN2SOCKS_ENGINE_ID,
            localPort = socksPort,
            binaryPath = binary.absolutePath,
            isNativeProcess = true,
            startedAtMs = System.currentTimeMillis()
        )
        return true
    }

    fun stopTun2SocksBridge() {
        stopEngine(TUN2SOCKS_ENGINE_ID)
        val sockFile = File(File(context.noBackupFilesDir, "engines"), "tun.sock")
        runCatching { sockFile.delete() }
    }

    /**
     * Starts the real bundled `libengine_singbox.so` router using a compiled `sing-box v1.14.x` JSON config,
     * exposing a live mixed SOCKS5/HTTP inbound and Clash API telemetry endpoint.
     */
    fun startSingBoxRouter(
        node: NodeConfig,
        settings: SereinSettings,
        rules: List<RoutingRule>,
        sidecarSocksPort: Int?,
        mixedInboundPort: Int = 10808,
        clashApiPort: Int = 9099,
        watchdogEnabled: Boolean = true,
        onRestarted: (Int) -> Unit = {}
    ): Pair<EngineProcessHandle, Int>? {
        val binary = File(context.applicationInfo.nativeLibraryDir, "libengine_singbox.so")
        if (!binary.exists() || !binary.canExecute()) return null

        val dir = File(context.noBackupFilesDir, "engines").apply { mkdirs() }
        val cfgFile = File(dir, "singbox_runtime.json")
        val jsonText = SingBoxConfigCompiler.compile(
            SingBoxConfigCompiler.CompileOptions(
                node = node,
                settings = settings,
                rules = rules,
                mixedInboundPort = mixedInboundPort,
                clashApiPort = clashApiPort,
                sidecarSocksPort = sidecarSocksPort,
                includeTunInbound = false
            )
        )
        cfgFile.writeText(jsonText)

        stopEngine("core-singbox")
        stoppingEngines.remove("core-singbox")

        val proc = ProcessBuilder(binary.absolutePath, "run", "-c", cfgFile.absolutePath)
            .directory(dir)
            .apply {
                resolveAndroidCaCertDirs()?.let { environment()["SSL_CERT_DIR"] = it }
            }
            .redirectErrorStream(true)
            .start()
        processes["core-singbox"] = proc
        attachProcessLogDrainer("core-singbox", proc)

        val handle = EngineProcessHandle(
            engineId = "core-singbox",
            localPort = mixedInboundPort,
            binaryPath = binary.absolutePath,
            isNativeProcess = true,
            startedAtMs = System.currentTimeMillis()
        )
        handles["core-singbox"] = handle

        if (watchdogEnabled) {
            launchWatchdog("core-singbox", binary, node, cfgFile, mixedInboundPort, onRestarted)
        }
        return handle to clashApiPort
    }

    private fun spawnSidecarProcess(
        engineId: String,
        binary: File,
        node: NodeConfig,
        configFile: File,
        port: Int
    ): Process {
        val normalized = engineId.lowercase()
        val envExtra = mutableMapOf<String, String>()
        resolveAndroidCaCertDirs()?.let { envExtra["SSL_CERT_DIR"] = it }
        val cmd = when {
            normalized.contains("anytls") -> buildList {
                add(binary.absolutePath)
                add("-l"); add("127.0.0.1:$port")
                add("-s"); add("${node.host}:${node.port}")
                add("-p"); add(node.params["password"].orEmpty())
                val sni = node.params["sni"].orEmpty()
                if (sni.isNotBlank()) {
                    add("-sni"); add(sni)
                }
            }
            normalized.contains("singbox") || normalized.contains("sing-box") -> listOf(
                binary.absolutePath,
                "run",
                "-c", configFile.absolutePath
            )
            normalized.contains("mieru") -> {
                envExtra["MIERU_CONFIG_JSON_FILE"] = configFile.absolutePath
                envExtra["MIERU_CONFIG_DIR"] = configFile.parentFile?.absolutePath ?: context.noBackupFilesDir.absolutePath
                listOf(binary.absolutePath, "run")
            }
            normalized.contains("xray") -> listOf(
                binary.absolutePath,
                "run",
                "-c", configFile.absolutePath
            )
            else -> listOf(
                binary.absolutePath,
                "--config", configFile.absolutePath,
                "--listen", "127.0.0.1:$port"
            )
        }
        return ProcessBuilder(cmd)
            .directory(context.noBackupFilesDir)
            .apply { environment().putAll(envExtra) }
            .redirectErrorStream(true)
            .start()
    }

    private fun launchWatchdog(
        engineId: String,
        binary: File,
        node: NodeConfig,
        configFile: File,
        port: Int,
        onRestarted: (Int) -> Unit
    ) {
        watchdogs[engineId] = scope.launch {
            var restarts = 0
            while (isActive && !stoppingEngines.contains(engineId)) {
                val proc = processes[engineId] ?: break
                val exitCode = runCatching { proc.waitFor() }.getOrDefault(-1)
                if (!isActive || stoppingEngines.contains(engineId)) break

                Log.w(TAG, "L5 engine '$engineId' exited unexpectedly (code=$exitCode). Restarting in ${WATCHDOG_DELAY_MS}ms.")
                delay(WATCHDOG_DELAY_MS)
                if (!isActive || stoppingEngines.contains(engineId)) break

                val respawned = runCatching {
                    spawnSidecarProcess(engineId, binary, node, configFile, port)
                }.getOrNull()

                if (respawned != null) {
                    restarts++
                    processes[engineId] = respawned
                    attachProcessLogDrainer(engineId, respawned)
                    onRestarted(restarts)
                } else {
                    Log.e(TAG, "Failed to restart L5 engine '$engineId'")
                    break
                }
            }
        }
    }

    private fun writeEngineConfig(engineId: String, node: NodeConfig, port: Int): File {
        val dir = File(context.noBackupFilesDir, "engines").apply { mkdirs() }
        val file = File(dir, "$engineId.json")
        val normalized = engineId.lowercase()
        val text = when {
            normalized.contains("mieru") || node.protocol == ProtocolType.MIERU -> {
                val rpcPort = allocateFreeLoopbackPort()
                MieruConfigCompiler.compile(node = node, socks5Port = port, rpcPort = rpcPort)
            }
            normalized.contains("singbox") || normalized.contains("sing-box") -> {
                SingBoxConfigCompiler.compile(
                    SingBoxConfigCompiler.CompileOptions(
                        node = node,
                        settings = SereinSettings(),
                        mixedInboundPort = port
                    )
                )
            }
            else -> {
                val json: JsonObject = buildJsonObject {
                    put("engineId", JsonPrimitive(engineId))
                    put("listen", JsonPrimitive("127.0.0.1:$port"))
                    put("protocol", JsonPrimitive(node.protocol.name))
                    put("host", JsonPrimitive(node.host))
                    put("port", JsonPrimitive(node.port))
                    put("skipCertVerify", JsonPrimitive(node.skipCertVerify))
                    put("utlsFingerprint", JsonPrimitive(node.utlsFingerprint))
                    put("tlsPadding", JsonPrimitive(node.tlsPadding))
                    put(
                        "params",
                        buildJsonObject {
                            node.params.forEach { (k, v) -> put(k, JsonPrimitive(v)) }
                        }
                    )
                }
                json.toString()
            }
        }
        file.writeText(text)
        return file
    }

    private fun resolveAndroidCaCertDirs(): String? {
        val dirs = listOf(
            "/apex/com.android.conscrypt/cacerts",
            "/system/etc/security/cacerts"
        ).filter { File(it).isDirectory }
        return dirs.takeIf { it.isNotEmpty() }?.joinToString(File.pathSeparator)
    }

    private fun engineLogFile(engineId: String): File {
        val dir = File(context.noBackupFilesDir, "engines").apply { mkdirs() }
        return File(dir, "$engineId.log")
    }

    private fun appendEngineLog(engineId: String, line: String) {
        runCatching {
            val file = engineLogFile(engineId)
            if (file.exists() && file.length() > MAX_ENGINE_LOG_BYTES) {
                val tail = file.readText().takeLast(MAX_ENGINE_LOG_BYTES / 2)
                file.writeText(tail)
            }
            file.appendText("${line.trimEnd()}\n")
        }
    }

    private fun attachProcessLogDrainer(engineId: String, proc: Process) {
        logDrainers.remove(engineId)?.cancel()
        runCatching {
            val file = engineLogFile(engineId)
            if (file.exists() && file.length() > MAX_ENGINE_LOG_BYTES) {
                file.writeText("")
            }
        }
        logDrainers[engineId] = scope.launch {
            runCatching {
                proc.inputStream.bufferedReader().useLines { lines ->
                    lines.forEach { line ->
                        Log.i(TAG, "[$engineId] $line")
                        appendEngineLog(engineId, line)
                    }
                }
            }
        }
    }

    companion object {
        private const val TAG = "SereinEngineMgr"
        const val TUN2SOCKS_ENGINE_ID = "engine-tun2socks"
        const val WATCHDOG_DELAY_MS = 200L
        private const val MAX_ENGINE_LOG_BYTES = 32 * 1024
    }
}

/**
 * Optional reflection bridge into Go `libcore.aar` (`gomobile bind ./bridge/mobile`).
 * Allows Serein Android to compile & run cleanly even before `libcore.aar` is built,
 * while seamlessly activating native Go core as soon as `android/app/libs/libcore.aar` is present.
 */
class GoCoreBridgeAdapter {

    private val candidateClasses = listOf(
        "eu.w0x7ce.serein.core.bridge.SereinCore",
        "mobile.Mobile",
        "sereincore.Sereincore"
    )

    private val resolvedClass: Class<*>? by lazy {
        candidateClasses.firstNotNullOfOrNull { name ->
            runCatching { Class.forName(name) }.getOrNull()
        }
    }

    fun isAvailable(): Boolean = resolvedClass != null

    /**
     * Reports whether the loaded `libcore.aar` includes a real registered in-process sing-box TUN backend.
     * Defaults to `false` for stub/missing bridges so Serein never opens an undrained TUN descriptor.
     */
    fun supportsTun(): Boolean {
        val cls = resolvedClass ?: return false
        return runCatching {
            val method = cls.methods.firstOrNull {
                it.name.equals("supportsTun", ignoreCase = true) && it.parameterCount == 0
            } ?: return@runCatching false
            (method.invoke(null) as? Boolean) ?: false
        }.getOrDefault(false)
    }

    fun coreVersion(): String? {
        val cls = resolvedClass ?: return null
        return runCatching {
            val method = cls.methods.firstOrNull { it.name.equals("version", ignoreCase = true) && it.parameterCount == 0 }
            method?.invoke(null)?.toString()
        }.getOrNull()
    }

    fun startCore(tunFd: Int, configJson: String): Result<Unit> = runCatching {
        val cls = resolvedClass ?: error("libcore.aar not bundled")
        val method = cls.methods.firstOrNull { m ->
            (m.name == "start" || m.name == "startTunnel") &&
                m.parameterCount == 2 &&
                m.parameterTypes[1] == String::class.java &&
                (m.parameterTypes[0] == Long::class.javaPrimitiveType || m.parameterTypes[0] == Int::class.javaPrimitiveType)
        } ?: error("SereinCore start(fd, configJson) entrypoint not found")
        val fdArg: Any = if (method.parameterTypes[0] == Long::class.javaPrimitiveType) tunFd.toLong() else tunFd
        method.invoke(null, fdArg, configJson)
    }

    fun stopCore() {
        val cls = resolvedClass ?: return
        runCatching {
            val method = cls.methods.firstOrNull {
                (it.name == "stop" || it.name == "stopTunnel") && it.parameterCount == 0
            }
            method?.invoke(null)
        }
    }
}
