package eu.w0x7ce.serein

import eu.w0x7ce.serein.data.StarterDataFactory
import eu.w0x7ce.serein.i18n.LanguageSpec
import eu.w0x7ce.serein.i18n.SereinStringPackRegistry
import eu.w0x7ce.serein.i18n.SereinStrings
import eu.w0x7ce.serein.i18n.packs.EnStrings
import eu.w0x7ce.serein.i18n.packs.ZhCnStrings
import eu.w0x7ce.serein.model.SereinSettings
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Modifier
import java.util.Locale

class SereinI18nTest {

    @After
    fun tearDown() {
        SereinStringPackRegistry.unregister("ja")
    }

    @Test
    fun builtInPacksAreRegistered() {
        val tags = SereinStringPackRegistry.registeredLanguages().map { it.tag }
        assertTrue(tags.contains("en"))
        assertTrue(tags.contains("zh-CN"))
    }

    @Test
    fun resolvesExactAndBcp47Fallbacks() {
        assertEquals("en", SereinStringPackRegistry.resolveSpec("en").tag)
        assertEquals("en", SereinStringPackRegistry.resolveSpec("EN-GB").tag)
        assertEquals("zh-CN", SereinStringPackRegistry.resolveSpec("zh-CN").tag)
        assertEquals("zh-CN", SereinStringPackRegistry.resolveSpec("zh_cn").tag)
        assertEquals("zh-CN", SereinStringPackRegistry.resolveSpec("zh-Hans-CN").tag)
        assertEquals("zh-CN", SereinStringPackRegistry.resolveSpec("zh-SG").tag)
        assertEquals("zh-CN", SereinStringPackRegistry.resolveSpec("zh-TW").tag)
        assertEquals("zh-CN", SereinStringPackRegistry.resolveSpec("zh").tag)
        assertEquals("en", SereinStringPackRegistry.resolveSpec("xx-YY").tag)
    }

    @Test
    fun followsSystemLocaleProperly() {
        assertEquals(
            "zh-CN",
            SereinStringPackRegistry.resolveSpec(SereinStringPackRegistry.SYSTEM_TAG, Locale.SIMPLIFIED_CHINESE).tag
        )
        assertEquals(
            "en",
            SereinStringPackRegistry.resolveSpec(SereinStringPackRegistry.SYSTEM_TAG, Locale.US).tag
        )
        assertEquals(
            "en",
            SereinStringPackRegistry.resolveSpec(SereinStringPackRegistry.SYSTEM_TAG, Locale.FRANCE).tag
        )
    }

    @Test
    fun supportsDynamicThirdLanguageRegistration() {
        val mockJa = EnStrings.copy(
            languageSpec = LanguageSpec(tag = "ja", nativeName = "日本語", englishName = "Japanese"),
            tabs = EnStrings.tabs.copy(home = "接続", profiles = "プロファイル", engine = "エンジン")
        )
        SereinStringPackRegistry.register(mockJa.languageSpec) { mockJa }

        assertTrue(SereinStringPackRegistry.isRegistered("ja"))
        assertTrue(SereinStringPackRegistry.registeredLanguages().any { it.tag == "ja" })

        val resolved = SereinStringPackRegistry.resolve("ja-JP")
        assertEquals("接続", resolved.tabs.home)
        // Partial pack inherits English defaults cleanly for untouched sections
        assertEquals(EnStrings.common.cancel, resolved.common.cancel)

        assertTrue(SereinStringPackRegistry.unregister("ja"))
        assertFalse(SereinStringPackRegistry.isRegistered("ja"))
        // Default pack cannot be unregistered
        assertFalse(SereinStringPackRegistry.unregister("en"))
    }

    @Test
    fun enAndZhCnPacksHaveNoBlankValues() {
        val enBlank = findBlankStrings(EnStrings, "EnStrings")
        val zhBlank = findBlankStrings(ZhCnStrings, "ZhCnStrings")
        assertTrue("Blank keys in EnStrings: $enBlank", enBlank.isEmpty())
        assertTrue("Blank keys in ZhCnStrings: $zhBlank", zhBlank.isEmpty())
    }

    @Test
    fun enPackContainsZeroCjkCharacters() {
        val cjkRegex = Regex("[\\u4E00-\\u9FFF]")
        val leaks = mutableListOf<String>()
        collectStrings(EnStrings, "EnStrings") { path, value ->
            if (cjkRegex.containsMatchIn(value)) {
                leaks += "$path='$value'"
            }
        }
        assertTrue("CJK leaked into EnStrings: $leaks", leaks.isEmpty())
    }

    @Test
    fun templatePlaceholdersMatchAcrossEnAndZhCn() {
        val tokenRegex = Regex("\\{\\d+}")
        val enMap = linkedMapOf<String, String>()
        val zhMap = linkedMapOf<String, String>()
        collectStrings(EnStrings, "root") { path, value -> enMap[path] = value }
        collectStrings(ZhCnStrings, "root") { path, value -> zhMap[path] = value }

        val mismatches = mutableListOf<String>()
        enMap.forEach { (path, enVal) ->
            if (path.startsWith("root.languageSpec")) return@forEach
            val zhVal = zhMap[path] ?: return@forEach
            val enTokens = tokenRegex.findAll(enVal).map { it.value }.toSet()
            val zhTokens = tokenRegex.findAll(zhVal).map { it.value }.toSet()
            if (enTokens != zhTokens) {
                mismatches += "$path: en=$enTokens zh=$zhTokens"
            }
        }
        assertTrue("Placeholder mismatches: $mismatches", mismatches.isEmpty())
    }

    @Test
    fun registryVersionIncrementsOnRegisterAndUnregister() {
        val before = SereinStringPackRegistry.registryVersion.value
        val mockJa = EnStrings.copy(
            languageSpec = LanguageSpec(tag = "ja", nativeName = "日本語", englishName = "Japanese")
        )
        SereinStringPackRegistry.register(mockJa.languageSpec) { mockJa }
        val afterRegister = SereinStringPackRegistry.registryVersion.value
        assertTrue(afterRegister > before)

        assertTrue(SereinStringPackRegistry.unregister("ja"))
        val afterUnregister = SereinStringPackRegistry.registryVersion.value
        assertTrue(afterUnregister > afterRegister)
    }

    @Test
    fun legacySettingsJsonDefaultsLanguageTagToSystem() {
        val json = Json { ignoreUnknownKeys = true }
        val legacyJson = """{"themeId":"MIDNIGHT","vpnConsentAccepted":true}"""
        val decoded = json.decodeFromString<SereinSettings>(legacyJson)
        assertEquals("system", decoded.languageTag)
        assertTrue(decoded.vpnConsentAccepted)
    }

    @Test
    fun legacyDemoSnapshotDetectionWorksAndStarterIsFlaggedAsDemo() {
        val starter = StarterDataFactory.createStarterSnapshot("en")
        assertTrue(starter.isDemoData)
        assertTrue(StarterDataFactory.isLegacyUnmodifiedDemo(starter))

        val realSnapshot = starter.copy(
            profiles = starter.profiles + starter.profiles.first().copy(id = "prof-real-123")
        )
        assertFalse(StarterDataFactory.isLegacyUnmodifiedDemo(realSnapshot))
    }

    @Test
    fun userFacingStringsContainNoInternalJargon() {
        val forbidden = listOf("L4 ", "L5 ", "Track A", "Track B", "libengine_", "Watchdog", "Overlay", "DCL", "16 KB")
        val leaks = mutableListOf<String>()
        listOf("EnStrings" to EnStrings, "ZhCnStrings" to ZhCnStrings).forEach { (name, pack) ->
            collectStrings(pack, name) { path, value ->
                forbidden.forEach { term ->
                    if (value.contains(term, ignoreCase = false)) {
                        leaks += "$path contains '$term': $value"
                    }
                }
            }
        }
        assertTrue("Internal jargon leaked into UI copy: $leaks", leaks.isEmpty())
    }

    private fun findBlankStrings(obj: SereinStrings, rootName: String): List<String> {
        val blanks = mutableListOf<String>()
        collectStrings(obj, rootName) { path, value ->
            if (value.isBlank()) blanks += path
        }
        return blanks
    }

    private fun collectStrings(
        target: Any?,
        path: String,
        visitor: (String, String) -> Unit
    ) {
        if (target == null) return
        when (target) {
            is String -> visitor(path, target)
            is Boolean, is Number, is Enum<*> -> return
            is Map<*, *> -> target.forEach { (k, v) ->
                collectStrings(v, "$path[$k]", visitor)
            }
            is Collection<*> -> target.forEachIndexed { idx, v ->
                collectStrings(v, "$path[$idx]", visitor)
            }
            else -> {
                val cls = target.javaClass
                if (!cls.name.startsWith("eu.w0x7ce.serein.i18n.")) return
                cls.declaredFields
                    .filter { !Modifier.isStatic(it.modifiers) && !it.isSynthetic }
                    .forEach { field ->
                        field.isAccessible = true
                        collectStrings(field.get(target), "$path.${field.name}", visitor)
                    }
            }
        }
    }
}
