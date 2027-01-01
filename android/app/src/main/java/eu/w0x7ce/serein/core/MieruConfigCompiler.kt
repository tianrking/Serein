package eu.w0x7ce.serein.core

import eu.w0x7ce.serein.model.NodeConfig
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/**
 * Generates an exact `enfein/mieru v3.41.0` ClientConfig JSON (matching `pkg/appctl/proto/clientcfg.proto`).
 * Executed via `MIERU_CONFIG_JSON_FILE=<path> libengine_mieru.so run`.
 */
object MieruConfigCompiler {

    fun compile(
        node: NodeConfig,
        socks5Port: Int,
        rpcPort: Int
    ): String {
        val p = node.params
        val username = p["username"].takeUnless { it.isNullOrBlank() } ?: "serein"
        val password = p["password"].orEmpty()
        val transport = (p["transport"] ?: "TCP").uppercase().let {
            if (it == "UDP") "UDP" else "TCP"
        }
        val multiplexing = p["multiplexing"].takeUnless { it.isNullOrBlank() } ?: "MULTIPLEXING_LOW"
        val mtu = p["mtu"]?.toIntOrNull()?.coerceIn(1280, 1500) ?: 1400
        val isIpv4 = Regex("""^\d{1,3}(\.\d{1,3}){3}$""").matches(node.host)

        val root = buildJsonObject {
            putJsonArray("profiles") {
                add(buildJsonObject {
                    put("profileName", "serein")
                    putJsonObject("user") {
                        put("name", username)
                        put("password", password)
                    }
                    putJsonArray("servers") {
                        add(buildJsonObject {
                            if (isIpv4) {
                                put("ipAddress", node.host)
                            } else {
                                put("domainName", node.host)
                            }
                            putJsonArray("portBindings") {
                                add(buildJsonObject {
                                    put("port", node.port)
                                    put("protocol", transport)
                                })
                            }
                        })
                    }
                    if (transport == "UDP") {
                        put("mtu", mtu)
                    }
                    putJsonObject("multiplexing") {
                        put("level", multiplexing)
                    }
                    put("handshakeMode", "HANDSHAKE_STANDARD")
                })
            }
            put("activeProfile", "serein")
            put("rpcPort", rpcPort)
            put("socks5Port", socks5Port)
            put("socks5ListenLAN", false)
            put("loggingLevel", "ERROR")
            putJsonObject("advancedSettings") {
                put("noCheckUpdate", true)
            }
        }
        return root.toString()
    }
}
