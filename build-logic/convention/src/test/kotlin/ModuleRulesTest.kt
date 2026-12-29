import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class ModuleRulesTest {
    @Test
    fun coreMayDependOnCore() {
        assertNull(ModuleRules.violations(":shared:core:network", ":shared:core:common"))
    }

    @Test
    fun coreMayNotDependOutsideCore() {
        assertNotNull(ModuleRules.violations(":shared:core:common", ":shared:playback"))
    }

    @Test
    fun platformsNeverDependOnEachOther() {
        assertNotNull(ModuleRules.violations(":shared:platform:twitch", ":shared:platform:kick"))
        assertNotNull(ModuleRules.violations(":shared:platform:kick", ":shared:platform:twitch"))
    }

    @Test
    fun featureNeverDependsOnConcretePlatform() {
        assertNotNull(ModuleRules.violations(":shared:feature:player", ":shared:platform:twitch"))
        assertNotNull(ModuleRules.violations(":shared:feature:player", ":shared:platform:kick"))
    }

    @Test
    fun featureMayDependOnPlatformApi() {
        assertNull(ModuleRules.violations(":shared:feature:player", ":shared:platform:api"))
    }

    @Test
    fun featurePlayerMayUsePlayback() {
        assertNull(ModuleRules.violations(":shared:feature:player", ":shared:playback"))
    }

    @Test
    fun playerUiMayNotUsePlayback() {
        assertNotNull(ModuleRules.violations(":androidApp:feature-ui:player", ":shared:playback"))
    }

    @Test
    fun androidUiMayNotReachIntoSharedNonFeature() {
        assertNotNull(ModuleRules.violations(":androidApp:feature-ui:player", ":shared:chat"))
    }

    @Test
    fun androidUiMayDependOnDesignsystemAndFeatures() {
        assertNull(ModuleRules.violations(":androidApp:feature-ui:player", ":androidApp:designsystem"))
        assertNull(ModuleRules.violations(":androidApp:feature-ui:player", ":shared:feature:player"))
    }

    @Test
    fun appBindsConcretePlatforms() {
        assertNull(ModuleRules.violations(":androidApp:app", ":shared:platform:twitch"))
    }

    @Test
    fun featureUiMayUseFeatureAndDesignsystem() {
        assertNull(ModuleRules.violations(":androidApp:feature-ui:following", ":shared:feature:following"))
        assertNull(ModuleRules.violations(":androidApp:feature-ui:following", ":androidApp:designsystem"))
    }

    @Test
    fun featureUiMayNotUseCore() {
        assertNotNull(ModuleRules.violations(":androidApp:feature-ui:following", ":shared:core:model"))
    }

    @Test
    fun designsystemMayUseFeatureCommon() {
        assertNull(ModuleRules.violations(":androidApp:designsystem", ":shared:feature:common"))
    }

    @Test
    fun featureTestingMayNotUseTwitch() {
        assertNotNull(ModuleRules.violations(":shared:feature:testing", ":shared:platform:twitch"))
    }

    @Test
    fun onlyTheAppleModuleMayJoinPlatformsForSwift() {
        listOf(":shared:platform:twitch", ":shared:platform:kick").forEach { platform ->
            assertNull(ModuleRules.violations(":shared:apple", platform))
            assertNotNull(ModuleRules.violations(":shared:feature:browse", platform))
            assertNotNull(ModuleRules.violations(":shared:playback", platform))
            assertNotNull(ModuleRules.violations(":shared:platform:api", platform))
        }
    }

    @Test
    fun aPlatformMayUseItselfInItsTests() {
        assertNull(ModuleRules.violations(":shared:platform:twitch", ":shared:platform:twitch"))
    }

    @Test
    fun nothingInSharedDependsOnTheAppleModule() {
        assertNotNull(ModuleRules.violations(":shared:feature:browse", ":shared:apple"))
        assertNull(ModuleRules.violations(":shared:apple", ":shared:feature:browse"))
    }

    @Test
    fun theCommonUiMayUseOnlyFeaturesAndItself() {
        val ui = ":apps:android:common:ui"
        assertNull(ModuleRules.violations(ui, ":shared:feature:common"))
        assertNull(ModuleRules.violations(ui, ui))
        listOf(
            ":shared:playback",
            ":shared:core:model",
            ":apps:android:common:app",
            ":apps:android:phone",
            ":androidApp:designsystem",
        ).forEach { assertNotNull(ModuleRules.violations(ui, it), it) }
    }

    @Test
    fun thePhoneAndTvScreensMayNotUseEachOther() {
        assertNotNull(ModuleRules.violations(":apps:android:phone", ":apps:android:tv"))
        assertNotNull(ModuleRules.violations(":apps:android:tv", ":apps:android:phone"))
        listOf(":apps:android:phone", ":apps:android:tv").forEach { screens ->
            assertNull(ModuleRules.violations(screens, ":apps:android:common:ui"))
            assertNull(ModuleRules.violations(screens, ":apps:android:common:app"))
            assertNull(ModuleRules.violations(screens, screens))
        }
    }

    @Test
    fun onlyTheAppUsesThePhoneAndTvScreens() {
        listOf(":apps:android:phone", ":apps:android:tv").forEach { screens ->
            assertNull(ModuleRules.violations(":apps:android:app", screens))
            listOf(":apps:android:common:app", ":apps:android:common:ui", ":androidApp:app", ":tools:smoke").forEach {
                assertNotNull(ModuleRules.violations(it, screens), it)
            }
        }
    }

    @Test
    fun nothingUsesTheAppItself() {
        val app = ":apps:android:app"
        listOf(
            ":apps:android:phone",
            ":apps:android:tv",
            ":apps:android:common:app",
            ":apps:android:common:ui",
            ":androidApp:app",
            ":shared:feature:browse",
            ":tools:smoke",
        ).forEach { assertNotNull(ModuleRules.violations(it, app), it) }
        assertNull(ModuleRules.violations(app, app))
    }

    @Test
    fun theAppJoinsTheScreensWithTheCore() {
        listOf(":apps:android:common:app", ":apps:android:common:ui", ":shared:core:config").forEach {
            assertNull(ModuleRules.violations(":apps:android:app", it), it)
        }
    }

    @Test
    fun nothingNewUsesTheOldApp() {
        listOf(
            ":apps:android:app",
            ":apps:android:phone",
            ":apps:android:common:app",
            ":shared:feature:browse",
        ).forEach { module ->
            assertNotNull(ModuleRules.violations(module, ":androidApp:designsystem"), module)
            assertNotNull(ModuleRules.violations(module, ":androidApp:app"), module)
        }
        assertNull(ModuleRules.violations(":androidApp:app", ":androidApp:designsystem"))
    }

    @Test
    fun nothingInSharedUsesAnApp() {
        listOf(":shared:feature:player", ":shared:core:network", ":shared:apple").forEach { module ->
            assertNotNull(ModuleRules.violations(module, ":apps:android:common:app"), module)
        }
    }

    @Test
    fun theCommonAppModuleBindsConcretePlatforms() {
        assertNull(ModuleRules.violations(":apps:android:common:app", ":shared:platform:twitch"))
        assertNull(ModuleRules.violations(":apps:android:common:app", ":shared:platform:kick"))
    }
}
