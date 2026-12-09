package com.example.configlab

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Every rule ConfigLab uses to explain SDK levels, permissions, devices and manifest attributes. */
class ConfigRulesTest {

    @Test fun androidVersion_namesEverySupportedLevel() {
        assertEquals("7.0 Nougat", ConfigRules.androidVersion(24))
        assertEquals("12L", ConfigRules.androidVersion(32))
        assertEquals("14", ConfigRules.androidVersion(34))
        (21..36).forEach { assertFalse("API $it has a name", ConfigRules.androidVersion(it).startsWith("API")) }
        assertEquals("API 20", ConfigRules.androidVersion(20))
        assertEquals("API 40", ConfigRules.androidVersion(40))
    }

    @Test fun sdkRange_boundariesAreInclusive() {
        val r = ConfigRules.SdkRange(from = 29, to = 32)
        assertFalse(28 in r); assertTrue(29 in r); assertTrue(32 in r); assertFalse(33 in r)
        assertEquals("API 29–32", r.describe())
        assertEquals("API 33+", ConfigRules.SdkRange(from = 33).describe())
        assertEquals("up to API 32", ConfigRules.SdkRange(to = 32).describe())
        assertEquals("all versions", ConfigRules.SdkRange().describe())
    }

    /** One row per permission in the manifest: on which versions it is actually requested. */
    @Test fun permissionApplicability_table() {
        val table = mapOf(
            "android.permission.POST_NOTIFICATIONS" to (33..99),
            "android.permission.READ_MEDIA_IMAGES" to (33..99),
            "android.permission.HIGH_SAMPLING_RATE_SENSORS" to (31..99),
            "android.permission.ACTIVITY_RECOGNITION" to (29..99),
            "android.permission.READ_EXTERNAL_STORAGE" to (1..32),
            "android.permission.CAMERA" to (1..99),
            "android.permission.INTERNET" to (1..99)
        )
        table.forEach { (permission, expected) ->
            (21..36).forEach { sdk ->
                assertEquals("$permission on API $sdk", sdk in expected, ConfigRules.appliesOn(permission, sdk))
            }
        }
    }

    @Test fun storageSwitch_atAndroid13_neverLeavesAGapOrOverlap() {
        (24..36).forEach { sdk ->
            val old = ConfigRules.appliesOn("android.permission.READ_EXTERNAL_STORAGE", sdk)
            val new = ConfigRules.appliesOn("android.permission.READ_MEDIA_IMAGES", sdk)
            assertTrue("exactly one storage permission on API $sdk", old xor new)
        }
    }

    @Test fun runtimePermissions_needBothDeviceAndTargetAtLeast23() {
        assertTrue(ConfigRules.usesRuntimePermissions(23, 23))
        assertTrue(ConfigRules.usesRuntimePermissions(24, 34))
        assertFalse(ConfigRules.usesRuntimePermissions(22, 34))
        assertFalse(ConfigRules.usesRuntimePermissions(34, 22))
    }

    @Test fun protectionNames() {
        assertEquals(listOf("normal", "dangerous", "signature", "signatureOrSystem", "internal"), (0..4).map(ConfigRules::protectionName))
        assertEquals("other(9)", ConfigRules.protectionName(9))
    }

    @Test fun deviceClass_breakpointsMatchTheSw600And720Folders() {
        assertEquals("Phone", ConfigRules.deviceClass(320))
        assertEquals("Phone", ConfigRules.deviceClass(599))
        assertEquals("Small tablet / foldable (sw600dp)", ConfigRules.deviceClass(600))
        assertEquals("Small tablet / foldable (sw600dp)", ConfigRules.deviceClass(719))
        assertEquals("Large tablet (sw720dp)", ConfigRules.deviceClass(720))
    }

    @Test fun densityBuckets_atTheirBoundaries() {
        val expected = mapOf(120 to "ldpi", 121 to "mdpi", 160 to "mdpi", 240 to "hdpi", 320 to "xhdpi",
            420 to "xxhdpi", 480 to "xxhdpi", 481 to "xxxhdpi", 640 to "xxxhdpi")
        expected.forEach { (dpi, bucket) -> assertEquals("$dpi dpi", bucket, ConfigRules.densityBucket(dpi)) }
    }

    @Test fun launchModes() {
        assertEquals(listOf("standard", "singleTop", "singleTask", "singleInstance", "singleInstancePerTask"),
            (0..4).map(ConfigRules::launchModeName))
        assertEquals("unknown(7)", ConfigRules.launchModeName(7))
    }

    @Test fun configChanges_decodeTheBitmask() {
        // The value ConfigLab's manifest produces: orientation|screenSize|screenLayout|smallestScreenSize|keyboardHidden
        val bits = 0x0080 or 0x0400 or 0x0100 or 0x0800 or 0x0020
        assertEquals(listOf("orientation", "screenSize", "screenLayout", "smallestScreenSize", "keyboardHidden"),
            ConfigRules.configChangesNames(bits))
        assertEquals(emptyList<String>(), ConfigRules.configChangesNames(0))
        assertEquals(listOf("locale"), ConfigRules.configChangesNames(0x0004))
    }

    @Test fun shortName() {
        assertEquals("CAMERA", ConfigRules.shortName("android.permission.CAMERA"))
        assertEquals("plain", ConfigRules.shortName("plain"))
    }
}
