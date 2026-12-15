package com.th3web.lean.data

import android.app.Application
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.mutablePreferencesOf
import androidx.datastore.preferences.preferencesDataStoreFile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34])
class SettingsMigrationRobolectricTest {
    @Test
    fun freshSettingsUseTheNekoBoxBaseline() = runBlocking {
        val preferences = SettingsMigration.migrate(emptyPreferences())

        assertEquals(SettingsDefaults.SCHEMA_VERSION, preferences[SettingsKeys.SCHEMA_VERSION])
        assertEquals(SettingsDefaults.SERVICE_MODE, preferences[SettingsKeys.SERVICE_MODE])
        assertEquals(SettingsDefaults.IPV6, preferences[SettingsKeys.IPV6])
        assertEquals(SettingsDefaults.TUN_STACK, preferences[SettingsKeys.TUN_STACK])
        assertEquals(SettingsDefaults.TUN_MTU, preferences[SettingsKeys.TUN_MTU])
        assertEquals(SettingsDefaults.WG_MTU, preferences[SettingsKeys.WG_MTU])
        assertEquals(SettingsDefaults.SNIFF_ENABLED, preferences[SettingsKeys.SNIFF_ENABLED])
        assertFalse(preferences[SettingsKeys.SNIFF_OVERRIDE_DESTINATION]!!)
        assertFalse(preferences[SettingsKeys.SNIFF_RESOLVE_DESTINATION]!!)
        assertTrue(preferences[SettingsKeys.DNS_ROUTING]!!)
        assertTrue(preferences[SettingsKeys.FAKE_DNS]!!)
        assertTrue(preferences[SettingsKeys.RESET_CONNECTIONS_ON_NETWORK_CHANGE]!!)
        assertFalse(preferences[SettingsKeys.ALLOW_INSECURE]!!)
        assertEquals(SettingsDefaults.REMOTE_DNS, preferences[SettingsKeys.REMOTE_DNS])
        assertEquals(SettingsDefaults.DIRECT_DNS, preferences[SettingsKeys.DIRECT_DNS])
        assertEquals(SettingsDefaults.TEST_URL, preferences[SettingsKeys.PING_URL])
        assertEquals(SettingsDefaults.PROFILE_TEST_TIMEOUT_MS, preferences[SettingsKeys.PING_TIMEOUT])
        assertEquals(SettingsDefaults.ACTIVE_CONNECTION_TEST_TIMEOUT_MS, preferences[SettingsKeys.ACTIVE_CONNECTION_TEST_TIMEOUT])
        assertEquals(SettingsDefaults.SERVER_DOMAIN_STRATEGY, preferences[SettingsKeys.IP_STRATEGY])
        assertEquals(443, SettingsDefaults.HYSTERIA2_PORT)
        assertEquals(10, SettingsDefaults.HYSTERIA2_HOP_INTERVAL_SECONDS)
        assertEquals(0, SettingsDefaults.HYSTERIA2_BANDWIDTH_MBPS)
    }

    @Test
    fun aFreshInstallDoesNotOptItselfIntoHWIDOrTheUpdateCheck() = runBlocking {
        val preferences = SettingsMigration.migrate(emptyPreferences())

        assertEquals(null, preferences[SettingsKeys.SEND_HWID])
        assertEquals(null, preferences[SettingsKeys.CHECK_APP_UPDATES])
    }

    @Test
    fun anExplicitHWIDChoiceSurvivesTheMigrationChain() = runBlocking {
        val existing = mutablePreferencesOf(SettingsKeys.SEND_HWID to true)

        val preferences = SettingsMigration.migrate(existing.toPreferences())

        assertEquals(true, preferences[SettingsKeys.SEND_HWID])
    }

    @Test
    fun migrationPreservesExplicitExistingValuesAndAddsOnlyMissingKeys() = runBlocking {
        val existing = mutablePreferencesOf(
            SettingsKeys.IPV6 to true,
            SettingsKeys.TUN_MTU to 1_400,
            SettingsKeys.WG_MTU to 1_420,
            SettingsKeys.SNIFF_ENABLED to false,
            SettingsKeys.FAKE_DNS to false,
            SettingsKeys.RESET_CONNECTIONS_ON_NETWORK_CHANGE to false,
            SettingsKeys.ALLOW_INSECURE to true,
            SettingsKeys.REMOTE_DNS to "https://custom.example/dns-query",
            SettingsKeys.DIRECT_DNS to "https://dns.quad9.net/dns-query",
            SettingsKeys.PING_URL to "https://custom.example/ping",
            SettingsKeys.PING_TIMEOUT to 9_000,
            SettingsKeys.IP_STRATEGY to "prefer_ipv6",
        )

        val preferences = SettingsMigration.migrate(existing)

        assertTrue(preferences[SettingsKeys.IPV6]!!)
        assertEquals(1_400, preferences[SettingsKeys.TUN_MTU])
        assertEquals(1_420, preferences[SettingsKeys.WG_MTU])
        assertFalse(preferences[SettingsKeys.SNIFF_ENABLED]!!)
        assertFalse(preferences[SettingsKeys.FAKE_DNS]!!)
        assertFalse(preferences[SettingsKeys.RESET_CONNECTIONS_ON_NETWORK_CHANGE]!!)
        assertTrue(preferences[SettingsKeys.ALLOW_INSECURE]!!)
        assertEquals("https://custom.example/dns-query", preferences[SettingsKeys.REMOTE_DNS])
        assertEquals("https://dns.quad9.net/dns-query", preferences[SettingsKeys.DIRECT_DNS])
        assertEquals("https://custom.example/ping", preferences[SettingsKeys.PING_URL])
        assertEquals(9_000, preferences[SettingsKeys.PING_TIMEOUT])
        assertEquals("prefer_ipv6", preferences[SettingsKeys.IP_STRATEGY])
        assertEquals(SettingsDefaults.SERVICE_MODE, preferences[SettingsKeys.SERVICE_MODE])
        assertEquals(SettingsDefaults.ACTIVE_CONNECTION_TEST_TIMEOUT_MS, preferences[SettingsKeys.ACTIVE_CONNECTION_TEST_TIMEOUT])
    }

    @Test
    fun aV1InstallEndsOnTodaysBootstrapResolverAfterReplayingAllFourSteps() = runBlocking {
        val v1Install = mutablePreferencesOf(
            SettingsKeys.SCHEMA_VERSION to 1,
            SettingsKeys.DIRECT_DNS to "https://223.5.5.5/dns-query",
            SettingsKeys.IP_STRATEGY to "prefer_ipv4",
        )

        val preferences = SettingsMigration.migrate(v1Install)

        assertEquals(SettingsDefaults.DIRECT_DNS, preferences[SettingsKeys.DIRECT_DNS])
        assertEquals("local", preferences[SettingsKeys.DIRECT_DNS])
        assertEquals("auto", preferences[SettingsKeys.IP_STRATEGY])
        assertEquals(SettingsDefaults.SCHEMA_VERSION, preferences[SettingsKeys.SCHEMA_VERSION])
    }

    @Test
    fun upgradeFromV2LandsBackOnTheLocalResolverViaV3ThenV4() = runBlocking {
        val v2Install = mutablePreferencesOf(
            SettingsKeys.SCHEMA_VERSION to 2,
            SettingsKeys.DIRECT_DNS to "local",
            SettingsKeys.IP_STRATEGY to "auto",
        )

        val preferences = SettingsMigration.migrate(v2Install)

        assertEquals("local", preferences[SettingsKeys.DIRECT_DNS])
        assertEquals("auto", preferences[SettingsKeys.IP_STRATEGY])
        assertEquals(SettingsDefaults.SCHEMA_VERSION, preferences[SettingsKeys.SCHEMA_VERSION])
    }

    @Test
    fun upgradeFromV3RevertsTheAliDNSBootstrapRegression() = runBlocking {
        val v3Install = mutablePreferencesOf(
            SettingsKeys.SCHEMA_VERSION to 3,
            SettingsKeys.DIRECT_DNS to "https://223.5.5.5/dns-query",
        )

        val preferences = SettingsMigration.migrate(v3Install)

        assertEquals("local", preferences[SettingsKeys.DIRECT_DNS])
        assertEquals(SettingsDefaults.SCHEMA_VERSION, preferences[SettingsKeys.SCHEMA_VERSION])
    }

    @Test
    fun upgradeFromV3KeepsAUserchosenBootstrapResolver() = runBlocking {
        val v3Install = mutablePreferencesOf(
            SettingsKeys.SCHEMA_VERSION to 3,
            SettingsKeys.DIRECT_DNS to "1.1.1.1",
        )

        val preferences = SettingsMigration.migrate(v3Install)

        assertEquals("1.1.1.1", preferences[SettingsKeys.DIRECT_DNS])
    }

    @Test
    fun upgradeFromV4MovesBothTheDormantPingURLAndTheTCPProtocolDefault() = runBlocking {
        val v4Install = mutablePreferencesOf(
            SettingsKeys.SCHEMA_VERSION to 4,
            SettingsKeys.PING_PROTOCOL to "TCP",
            SettingsKeys.PING_URL to "http://cp.cloudflare.com/",
        )

        val preferences = SettingsMigration.migrate(v4Install)

        assertEquals(SettingsDefaults.PING_PROTOCOL, preferences[SettingsKeys.PING_PROTOCOL])
        assertEquals(SettingsDefaults.TEST_URL, preferences[SettingsKeys.PING_URL])
        assertEquals(SettingsDefaults.SCHEMA_VERSION, preferences[SettingsKeys.SCHEMA_VERSION])
    }

    @Test
    fun upgradeFromV4KeepsAUserchosenPingProtocolAndUrl() = runBlocking {
        val v4Install = mutablePreferencesOf(
            SettingsKeys.SCHEMA_VERSION to 4,
            SettingsKeys.PING_PROTOCOL to "ICMP",
            SettingsKeys.PING_URL to "https://my-own-check.example.com/204",
        )

        val preferences = SettingsMigration.migrate(v4Install)

        assertEquals("ICMP", preferences[SettingsKeys.PING_PROTOCOL])
        assertEquals("https://my-own-check.example.com/204", preferences[SettingsKeys.PING_URL])
    }

    @Test
    fun upgradeFromV5SwitchesTheTCPPingDefaultToURLTest() = runBlocking {
        val v5Install = mutablePreferencesOf(
            SettingsKeys.SCHEMA_VERSION to 5,
            SettingsKeys.PING_PROTOCOL to "TCP",
            SettingsKeys.PING_URL to SettingsDefaults.TEST_URL,
        )

        val preferences = SettingsMigration.migrate(v5Install)

        assertEquals(SettingsDefaults.PING_PROTOCOL, preferences[SettingsKeys.PING_PROTOCOL])
        assertEquals(SettingsDefaults.TEST_URL, preferences[SettingsKeys.PING_URL])
        assertEquals(SettingsDefaults.SCHEMA_VERSION, preferences[SettingsKeys.SCHEMA_VERSION])
    }

    @Test
    fun upgradeFromV6QuietsTheDefaultInfoLogLevel() = runBlocking {
        val v6Install = mutablePreferencesOf(
            SettingsKeys.SCHEMA_VERSION to 6,
            SettingsKeys.LOG_LEVEL to "info",
        )

        val preferences = SettingsMigration.migrate(v6Install)

        assertEquals(SettingsDefaults.LOG_LEVEL, preferences[SettingsKeys.LOG_LEVEL])
        assertEquals(SettingsDefaults.SCHEMA_VERSION, preferences[SettingsKeys.SCHEMA_VERSION])
    }

    @Test
    fun upgradeFromV6KeepsAUserchosenLogLevel() = runBlocking {
        val v6Install = mutablePreferencesOf(
            SettingsKeys.SCHEMA_VERSION to 6,
            SettingsKeys.LOG_LEVEL to "debug",
        )

        val preferences = SettingsMigration.migrate(v6Install)

        assertEquals("debug", preferences[SettingsKeys.LOG_LEVEL])
    }

    @Test
    fun upgradeFromV5KeepsAUserchosenPingProtocol() = runBlocking {
        val v5Install = mutablePreferencesOf(
            SettingsKeys.SCHEMA_VERSION to 5,
            SettingsKeys.PING_PROTOCOL to "HEAD",
        )

        val preferences = SettingsMigration.migrate(v5Install)

        assertEquals("HEAD", preferences[SettingsKeys.PING_PROTOCOL])
    }

    @Test
    fun freshSettingsMaterialiseTheURLTestPingDefault() = runBlocking {
        val preferences = SettingsMigration.migrate(emptyPreferences())

        assertEquals(SettingsDefaults.PING_PROTOCOL, preferences[SettingsKeys.PING_PROTOCOL])
        assertEquals(SettingsDefaults.TEST_URL, preferences[SettingsKeys.PING_URL])
    }

    @Test
    fun upgradeFromV2KeepsAUserchosenBootstrapResolver() = runBlocking {
        val v2Install = mutablePreferencesOf(
            SettingsKeys.SCHEMA_VERSION to 2,
            SettingsKeys.DIRECT_DNS to "9.9.9.9",
            SettingsKeys.IP_STRATEGY to "ipv6_only",
        )

        val preferences = SettingsMigration.migrate(v2Install)

        assertEquals("9.9.9.9", preferences[SettingsKeys.DIRECT_DNS])
        assertEquals("ipv6_only", preferences[SettingsKeys.IP_STRATEGY])
    }

    @Test
    fun upgradeKeepsAUserchosenBootstrapResolver() = runBlocking {
        val v1Install = mutablePreferencesOf(
            SettingsKeys.SCHEMA_VERSION to 1,
            SettingsKeys.DIRECT_DNS to "https://1.1.1.1/dns-query",
            SettingsKeys.IP_STRATEGY to "ipv4_only",
        )

        val preferences = SettingsMigration.migrate(v1Install)

        assertEquals("https://1.1.1.1/dns-query", preferences[SettingsKeys.DIRECT_DNS])
        assertEquals("ipv4_only", preferences[SettingsKeys.IP_STRATEGY])
    }

    @Test
    fun freshSettingsAlsoMaterialiseTheAppearanceDefaults() = runBlocking {
        val preferences = SettingsMigration.migrate(emptyPreferences())

        assertEquals(SettingsDefaults.THEME_SCHED_FROM, preferences[SettingsKeys.THEME_SCHED_FROM])
        assertEquals(SettingsDefaults.THEME_SCHED_TO, preferences[SettingsKeys.THEME_SCHED_TO])
        assertEquals(SettingsDefaults.SURFACE_TINT, preferences[SettingsKeys.SURFACE_TINT])
        assertEquals(SettingsDefaults.ACCENT_CHROMA, preferences[SettingsKeys.ACCENT_CHROMA])
        assertEquals(SettingsDefaults.QUICK_PEEK, preferences[SettingsKeys.QUICK_PEEK])
        assertEquals(SettingsDefaults.HOME_BLOCKS, preferences[SettingsKeys.HOME_BLOCKS])
        assertEquals(SettingsDefaults.LAT_T1, preferences[SettingsKeys.LAT_T1])
        assertEquals(SettingsDefaults.LAT_T2, preferences[SettingsKeys.LAT_T2])
        assertEquals(SettingsDefaults.LAT_T3, preferences[SettingsKeys.LAT_T3])
        assertEquals(SettingsDefaults.SELECTION_WASH, preferences[SettingsKeys.SELECTION_WASH])
        assertEquals("normal", preferences[SettingsKeys.CORNER_STYLE])
        assertEquals("custom", preferences[SettingsKeys.APPEARANCE_PRESET])
        assertTrue(preferences[SettingsKeys.SHOW_DIVIDERS]!!)
        assertFalse(preferences[SettingsKeys.AMOLED_TINT]!!)
    }

    @Test
    fun aCurrentInstallIsNotMigratedAgainAndGainsNoAppearanceKeys() = runBlocking {
        val current = mutablePreferencesOf(
            SettingsKeys.SCHEMA_VERSION to SettingsDefaults.SCHEMA_VERSION,
            SettingsKeys.THEME_MODE to "amoled",
        )

        assertFalse(SettingsMigration.shouldMigrate(current))
        val preferences = SettingsMigration.migrate(current)

        assertFalse(preferences.contains(SettingsKeys.CORNER_STYLE))
        assertFalse(preferences.contains(SettingsKeys.SURFACE_TINT))
        assertEquals("amoled", preferences[SettingsKeys.THEME_MODE])
    }

    @Test
    fun freshSettingsLockTheLocalProxyWithGeneratedCredentials() = runBlocking {
        val preferences = SettingsMigration.migrate(emptyPreferences())

        assertTrue(preferences[SettingsKeys.PROXY_AUTH]!!)
        assertEquals(SettingsDefaults.PROXY_USER, preferences[SettingsKeys.PROXY_USER])
        assertEquals(24, preferences[SettingsKeys.PROXY_PASSWORD]!!.length)
    }

    @Test
    fun upgradeLocksTheLocalProxyOfATunOnlyInstall() = runBlocking {
        val v8Install = mutablePreferencesOf(
            SettingsKeys.SCHEMA_VERSION to 8,
            SettingsKeys.SERVICE_MODE to SettingsDefaults.SERVICE_MODE_VPN,
        )

        val preferences = SettingsMigration.migrate(v8Install)

        assertTrue(preferences[SettingsKeys.PROXY_AUTH]!!)
        assertTrue(preferences[SettingsKeys.PROXY_PASSWORD]!!.isNotEmpty())
    }

    @Test
    fun upgradeLeavesAnAlreadyUsedLocalProxyOpen() = runBlocking {
        val v8Install = mutablePreferencesOf(
            SettingsKeys.SCHEMA_VERSION to 8,
            SettingsKeys.SERVICE_MODE to SettingsDefaults.SERVICE_MODE_PROXY,
        )

        val preferences = SettingsMigration.migrate(v8Install)

        assertFalse(preferences[SettingsKeys.PROXY_AUTH]!!)
        assertTrue(preferences[SettingsKeys.PROXY_PASSWORD]!!.isNotEmpty())
    }

    @Test
    fun runningTheMigrationAgainIsIdempotent() = runBlocking {
        val first = SettingsMigration.migrate(emptyPreferences())

        assertFalse(SettingsMigration.shouldMigrate(first))
        assertEquals(first, SettingsMigration.migrate(first))
    }

    @Test
    fun productionDataStoreMigrationPreservesLegacyCustomRuleSetsForRepository() = runBlocking {
        val file = context.preferencesDataStoreFile("lean_settings_migration_test")
        if (file.exists()) assertTrue(file.delete())
        val seedJob = SupervisorJob()
        val seedStore = PreferenceDataStoreFactory.create(
            scope = CoroutineScope(Dispatchers.IO + seedJob),
            produceFile = { file },
        )
        seedStore.edit { preferences ->
            preferences[SettingsKeys.CUSTOM_RULE_SETS] = setOf(
                " https://example.com/geoip.srs ",
                "https://example.com/geosite.srs",
                "not-a-url",
            )
            preferences[SettingsKeys.DIRECT_DNS] = "https://dns.quad9.net/dns-query"
        }
        seedJob.cancelAndJoin()

        val migrationJob = SupervisorJob()
        val migratedStore = PreferenceDataStoreFactory.create(
            migrations = listOf(SettingsMigration),
            scope = CoroutineScope(Dispatchers.IO + migrationJob),
            produceFile = { file },
        )
        try {
            val migrated = migratedStore.data.first()
            assertEquals(SettingsDefaults.SCHEMA_VERSION, migrated[SettingsKeys.SCHEMA_VERSION])
            assertFalse(migrated.contains(SettingsKeys.CUSTOM_RULE_SETS_STR))

            val settings = SettingsRepository(context, migratedStore).flow.first()
            assertEquals(
                setOf("https://example.com/geoip.srs", "https://example.com/geosite.srs"),
                settings.customRuleSets.toSet(),
            )
            assertEquals("https://dns.quad9.net/dns-query", settings.directDns)
        } finally {
            migrationJob.cancelAndJoin()
            if (file.exists()) assertTrue(file.delete())
        }
    }

    private val context
        get() = RuntimeEnvironment.getApplication()
}
