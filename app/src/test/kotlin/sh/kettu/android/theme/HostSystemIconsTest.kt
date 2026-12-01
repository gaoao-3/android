package sh.kettu.android.theme

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import sh.kettu.android.app.HostUiState
import sh.kettu.android.ui.hosts.platformDisplayName
import sh.kettu.kit.core.KettuJson
import sh.kettu.kit.model.HostDetails
import sh.kettu.kit.remote.KnownHost

class HostSystemIconsTest {

    @Test
    fun resolvesRawVersionedAndDistroSystemStrings() {
        val cases = listOf(
            // Apple family
            "darwin" to HostSystemBrand.MacOS,
            "macOS" to HostSystemBrand.MacOS,
            "macOS 26.1" to HostSystemBrand.MacOS,
            "Mac OS X 10.15" to HostSystemBrand.MacOS,
            "Mac" to HostSystemBrand.MacOS,
            "iOS 26.1" to HostSystemBrand.MacOS,
            "iPadOS 26.1" to HostSystemBrand.MacOS,
            "iPhone" to HostSystemBrand.MacOS,

            // Windows family
            "win32" to HostSystemBrand.Windows,
            "Windows" to HostSystemBrand.Windows,
            "Windows 11" to HostSystemBrand.Windows,
            "Windows 10.0.26100" to HostSystemBrand.Windows,
            "cygwin" to HostSystemBrand.Windows,

            // Linux distributions
            "Ubuntu 26.04.1 LTS" to HostSystemBrand.Ubuntu,
            "Ubuntu 24.04 on Windows (WSL2)" to HostSystemBrand.Ubuntu,
            "Kubuntu 24.04" to HostSystemBrand.Ubuntu,
            "Arch Linux" to HostSystemBrand.Arch,
            "archlinux" to HostSystemBrand.Arch,
            "Debian GNU/Linux 12 (bookworm)" to HostSystemBrand.Debian,
            "Fedora Linux 41 (Workstation Edition)" to HostSystemBrand.Fedora,
            "Bazzite 41" to HostSystemBrand.Fedora,
            "NixOS 25.05 (Warbler)" to HostSystemBrand.NixOS,
            "Manjaro Linux" to HostSystemBrand.Manjaro,
            "CachyOS Linux" to HostSystemBrand.CachyOS,
            "openSUSE Tumbleweed" to HostSystemBrand.OpenSUSE,
            "SUSE Linux Enterprise Server 15" to HostSystemBrand.OpenSUSE,
            "Alpine Linux v3.21" to HostSystemBrand.Alpine,
            "Kali GNU/Linux Rolling" to HostSystemBrand.Kali,
            "Linux Mint 22" to HostSystemBrand.LinuxMint,
            "Rocky Linux 9.4 (Blue Onyx)" to HostSystemBrand.Rocky,
            "CentOS Stream 9" to HostSystemBrand.CentOS,
            "AlmaLinux 9.4" to HostSystemBrand.AlmaLinux,
            "Red Hat Enterprise Linux 9.4" to HostSystemBrand.RedHat,
            "RHEL 9" to HostSystemBrand.RedHat,
            "Pop!_OS 24.04 LTS" to HostSystemBrand.PopOS,
            "EndeavourOS" to HostSystemBrand.EndeavourOS,
            "Gentoo Linux" to HostSystemBrand.Gentoo,
            "deepin 23" to HostSystemBrand.Deepin,
            "SteamOS 3.6" to HostSystemBrand.SteamOS,
            "Raspberry Pi OS" to HostSystemBrand.RaspberryPi,
            "Raspbian GNU/Linux 12" to HostSystemBrand.RaspberryPi,
            "elementary OS 8" to HostSystemBrand.Elementary,
            "Void Linux" to HostSystemBrand.VoidLinux,
            "Garuda Linux" to HostSystemBrand.Garuda,
            "Zorin OS 17" to HostSystemBrand.Zorin,

            // Other OSes & generic Linux fallback
            "FreeBSD 14.2-RELEASE" to HostSystemBrand.FreeBSD,
            "Android 16" to HostSystemBrand.Android,
            "ChromeOS 132" to HostSystemBrand.ChromeOS,
            "linux" to HostSystemBrand.Linux,
            "Linux 6.8.0" to HostSystemBrand.Linux,
            "Linux aarch64" to HostSystemBrand.Linux,
            "Slackware 15.0" to HostSystemBrand.Linux,
        )

        for ((input, expected) in cases) {
            assertEquals(expected, HostSystemBrand.from(input), "Unexpected brand for '$input'")
        }
    }

    @Test
    fun avoidsFalsePositivesAndReturnsNullForUnknownSystems() {
        assertNull(HostSystemBrand.from(null))
        assertNull(HostSystemBrand.from(""))
        assertNull(HostSystemBrand.from("   "))
        assertNull(HostSystemBrand.from("Web"))
        assertNull(HostSystemBrand.from("Research OS"))
        assertNull(HostSystemBrand.from("My Custom OS"))
        // aarch64 must not be mistaken for Arch Linux
        assertEquals(HostSystemBrand.Linux, HostSystemBrand.from("Linux aarch64"))
    }

    @Test
    fun everyBrandHasValidMultiLayerVectorArtwork() {
        for (brand in HostSystemBrand.entries) {
            val art = HostSystemBrandArt.of(brand)
            assertNotNull(art, "Missing MarkArt for $brand")
            assertTrue(art.color.isNotEmpty(), "Color layers empty for $brand")
            assertTrue(art.mono.isNotEmpty(), "Mono layers empty for $brand")
            for (layer in art.color + art.mono) {
                assertTrue(layer.d.isNotBlank(), "Empty SVG path in $brand")
                assertTrue(layer.d.first() == 'M' || layer.d.first() == 'm', "SVG path should start with moveTo in $brand")
            }
        }
    }

    @Test
    fun platformDisplayNameNormalizesCanonicalAndPreservesDistros() {
        assertEquals("macOS", platformDisplayName("darwin"))
        assertEquals("macOS 26.1", platformDisplayName("darwin 26.1"))
        assertEquals("Windows", platformDisplayName("win32"))
        assertEquals("Linux", platformDisplayName("linux"))
        assertEquals("Ubuntu 26.04.1 LTS", platformDisplayName("Ubuntu 26.04.1 LTS"))
        assertEquals("Arch Linux", platformDisplayName("Arch Linux"))
    }

    @Test
    fun hostUiStateEffectiveSystemPrefersLiveDetailsThenCachedThenPlatform() {
        val base = HostUiState(id = "h1", name = "DevBox", platform = "linux")
        assertEquals("linux", base.effectiveSystem)

        val cached = base.copy(system = "Ubuntu 26.04.1 LTS")
        assertEquals("Ubuntu 26.04.1 LTS", cached.effectiveSystem)

        val live = cached.copy(
            hostDetails = HostDetails(name = "DevBox", version = "0.1.42", system = "Arch Linux"),
        )
        assertEquals("Arch Linux", live.effectiveSystem)
    }

    @Test
    fun knownHostSystemFieldIsBackwardCompatibleInJson() {
        val key = ByteArray(32) { it.toByte() }
        val host = KnownHost(
            name = "Ubuntu Box",
            publicKey = key,
            platform = "linux",
            system = "Ubuntu 26.04.1 LTS",
        )
        val encoded = KettuJson.encodeToString(KnownHost.serializer(), host)
        val decoded = KettuJson.decodeFromString(KnownHost.serializer(), encoded)
        assertEquals("Ubuntu 26.04.1 LTS", decoded.system)
        assertEquals(host, decoded)

        // Legacy JSON without "system" still decodes cleanly with system == null
        val legacyJson = """{"name":"Old Host","publicKey":"${java.util.Base64.getEncoder().encodeToString(key)}","platform":"linux"}"""
        val legacyDecoded = KettuJson.decodeFromString(KnownHost.serializer(), legacyJson)
        assertNull(legacyDecoded.system)
        assertEquals("linux", legacyDecoded.platform)
    }
}
