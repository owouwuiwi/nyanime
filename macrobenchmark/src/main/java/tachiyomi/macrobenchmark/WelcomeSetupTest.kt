package tachiyomi.macrobenchmark

import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Direction
import androidx.test.uiautomator.UiDevice
import org.junit.Test
import java.util.regex.Pattern

/** Clear only the isolated benchmark package; never reset the user's installation. */
class WelcomeSetupTest {
    private val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
    private fun label(
        english: String,
        italian: String,
    ) = By.text(Pattern.compile("${Pattern.quote(english)}|${Pattern.quote(italian)}"))
    private val continueButton = label("Continue", "Continua")
    private val start = label("Finish setup", "Completa la guida")
    private val beyond = label("How it works", "Come funziona")
    private val saveTree = label("Create and verify PNG", "Crea e verifica il PNG")
    private val confirmSave = label("Confirm and save", "Confermo e salvo")
    private val turnOff = label("Turn off automatic backups", "Disattiva i backup automatici")
    private val enter = label("Start Nyanime", "Entra in Nyanime")
    private val local = label("Restore a backup file", "Ripristina un file backup")
    private val finalTitle = label("Start fresh or pick up where you left off", "Inizia da zero o riprendi da dove eri")

    private fun reset(fixture: String = "") {
        check(TARGET_PACKAGE.endsWith(".benchmark"))
        device.wakeUp()
        device.executeShellCommand("wm dismiss-keyguard")
        check(device.executeShellCommand("pm clear $TARGET_PACKAGE").contains("Success"))
        val activity = if (fixture.isEmpty()) "eu.kanade.tachiyomi.ui.main.MainActivity" else FIXTURE_ACTIVITY
        device.executeShellCommand("am start -W -n $TARGET_PACKAGE/$activity $fixture")
    }

    private fun next(title: androidx.test.uiautomator.BySelector) {
        clickFresh(device, continueButton)
        check(device.waitForFresh(title, 15_000))
    }

    private fun finishWelcome() {
        check(device.waitForFresh(label("Your space is ready", "Il tuo spazio è pronto"), 15_000))
        next(label("Make it yours", "Scegli il tuo stile"))
        next(label("You decide what to allow", "Decidi tu cosa consentire"))
        next(label("Choose your updates", "Scegli gli aggiornamenti"))
        next(finalTitle)
        clickFresh(device, start)
    }

    private fun completeFirstBackup(restart: Boolean = false) {
        check(device.waitForFresh(By.text("Beyond Code"), 15_000))
        check(!device.hasObject(By.text("Home")))
        scrollTo(beyond)
        clickFresh(device, beyond)
        val details = label("What you take with you", "Cosa porti con te")
        check(device.waitForFresh(details, 10_000))
        if (restart) {
            device.executeShellCommand("am force-stop $TARGET_PACKAGE")
            device.executeShellCommand("am start -W -n $TARGET_PACKAGE/eu.kanade.tachiyomi.ui.main.MainActivity")
            check(device.waitForFresh(details, 30_000))
            check(!device.hasObject(beyond))
        }
        scrollTo(continueButton)
        clickFresh(device, continueButton)
        val action = label("Save your first copy", "Salva la prima copia")
        check(device.waitForFresh(action, 10_000))
        if (restart) {
            device.pressBack()
            check(device.waitForFresh(details, 10_000))
            check(!device.hasObject(By.text("Home")))
            scrollTo(continueButton)
            clickFresh(device, continueButton)
            check(device.waitForFresh(action, 10_000))
        }
        scrollTo(saveTree)
        clickFresh(device, saveTree)
        check(device.waitForFresh(confirmSave, 10_000))
        if (restart) {
            // Cancelling the dialog must leave both the schedule and the first backup untouched.
            scrollTo(turnOff)
            clickFresh(device, turnOff)
            check(device.waitForFresh(By.checkable(true).checked(true), 5_000))
            clickFresh(device, label("Cancel", "Annulla"))
            check(device.waitForFresh(confirmSave, 10_000, exists = false))
            check(!device.hasObject(enter))
            scrollTo(saveTree)
            clickFresh(device, saveTree)
            check(device.waitForFresh(confirmSave, 10_000))
            scrollTo(turnOff)
            check(device.waitForFresh(By.checkable(true).checked(false), 5_000))
            clickFresh(device, turnOff)
            check(device.waitForFresh(By.checkable(true).checked(true), 5_000))
        }
        clickFresh(device, confirmSave)
        check(device.waitForFresh(label("Backup verified", "Backup verificato"), 90_000))
        scrollTo(enter)
        clickFresh(device, enter)
        val style = label("Use Flat", "Usa Flat")
        check(device.waitForFresh(style, 30_000))
        clickFresh(device, style)
    }

    private fun openAdvancedSettings() {
        check(device.waitForFresh(By.text("Home"), 30_000))
        clickFresh(device, label("More", "Altro"))
        val settings = label("Settings", "Impostazioni")
        scrollTo(settings)
        clickFresh(device, settings)
        val advanced = label("Advanced", "Avanzate")
        scrollTo(advanced)
        clickFresh(device, advanced)
    }

    private fun scrollTo(selector: androidx.test.uiautomator.BySelector) {
        if (device.waitForFresh(selector, 1_500)) return
        check(device.waitForFresh(By.scrollable(true), 10_000))
        repeat(8) {
            if (device.waitForFresh(selector, 100)) return
            device.findObject(By.scrollable(true)).scroll(Direction.DOWN, 0.7f)
        }
        check(device.waitForFresh(selector, 10_000))
    }

    @Test fun settingsReviewCompletesAndBackReturnsWithoutRepeatingInitialSetup() {
        reset()
        check(device.waitForFresh(label("Welcome to Nyanime", "Benvenuto in Nyanime"), 30_000))
        finishWelcome()
        completeFirstBackup()
        openAdvancedSettings()
        val guide = label("Onboarding guide", "Guida di benvenuto")
        val welcome = label("Welcome to Nyanime", "Benvenuto in Nyanime")
        check(device.waitForFresh(guide, 10_000))
        clickFresh(device, guide)
        check(device.waitForFresh(welcome, 15_000))
        check(device.waitForFresh(label("Your space is ready", "Il tuo spazio è pronto"), 15_000))
        next(label("Make it yours", "Scegli il tuo stile"))
        // Leaving a review must return to Settings, not finish the activity.
        device.pressBack()
        check(device.waitForFresh(welcome, 10_000))
        device.pressBack()
        check(device.waitForFresh(guide, 10_000))
        repeat(2) {
            clickFresh(device, guide)
            check(device.waitForFresh(welcome, 15_000))
            finishWelcome()
            check(device.waitForFresh(guide, 15_000))
            check(!device.hasObject(start))
        }
        // An interrupted manual review starts from the beginning the next time.
        clickFresh(device, guide)
        check(device.waitForFresh(label("Your space is ready", "Il tuo spazio è pronto"), 15_000))
        next(label("Make it yours", "Scegli il tuo stile"))
        device.executeShellCommand("am force-stop $TARGET_PACKAGE")
        device.executeShellCommand("am start -W -n $TARGET_PACKAGE/eu.kanade.tachiyomi.ui.main.MainActivity")
        openAdvancedSettings()
        clickFresh(device, guide)
        check(device.waitForFresh(welcome, 15_000))
        device.pressBack()
        check(device.waitForFresh(guide, 10_000))
    }

    @Test fun freshSetupResumesAfterRestartAndDoesNotRepeatAfterCompletion() {
        reset()
        check(device.waitForFresh(label("Welcome to Nyanime", "Benvenuto in Nyanime"), 30_000))
        check(device.waitForFresh(label("Your space is ready", "Il tuo spazio è pronto"), 15_000))
        check(
            device.executeShellCommand("ls -d /sdcard/Android/data/$TARGET_PACKAGE/files/Nyanime").contains("Nyanime"),
        )
        val brand = device.findObject(By.desc("Nyanime")).visibleBounds
        next(label("Make it yours", "Scegli il tuo stile"))
        check(device.findObject(By.desc("Nyanime")).visibleBounds == brand)
        device.executeShellCommand("am force-stop $TARGET_PACKAGE")
        device.executeShellCommand("am start -W -n $TARGET_PACKAGE/eu.kanade.tachiyomi.ui.main.MainActivity")
        check(device.waitForFresh(label("Make it yours", "Scegli il tuo stile"), 30_000))
        next(label("You decide what to allow", "Decidi tu cosa consentire"))
        // Denying notifications updates the screen immediately and remains optional.
        clickFresh(device, label("Allow", "Consenti"))
        val deny = By.res(Pattern.compile(".*:id/permission_deny_button"))
        check(device.waitForFresh(deny, 10_000))
        clickFresh(device, deny)
        check(device.waitForFresh(continueButton, 10_000))
        // Optional permissions must not block the footer.
        next(label("Choose your updates", "Scegli gli aggiornamenti"))
        next(finalTitle)
        clickFresh(device, start)
        check(device.waitForFresh(start, 15_000, exists = false))
        completeFirstBackup(restart = true)
        check(device.waitForFresh(By.text("Home"), 30_000))
        device.executeShellCommand("am force-stop $TARGET_PACKAGE")
        device.executeShellCommand("am start -W -n $TARGET_PACKAGE/eu.kanade.tachiyomi.ui.main.MainActivity")
        check(device.waitForFresh(By.text("Home"), 30_000))
        check(!device.hasObject(label("Welcome to Nyanime", "Benvenuto in Nyanime")))
        check(!device.hasObject(label("Choose your updates", "Scegli gli aggiornamenti")))
        check(!device.hasObject(label("Connect Nyanime Cloud", "Collega Nyanime Cloud")))
        check(!device.hasObject(beyond))
        check(!device.hasObject(saveTree))
    }

    @Test fun invalidLocalBackupCannotStartRestoration() {
        reset("--ez welcome_backup true --ez invalid_backup true")
        check(device.waitForFresh(finalTitle, 30_000))
        clickFresh(device, local)
        val latest = label("LATEST BACKUP", "ULTIMO BACKUP")
        scrollTo(latest)
        clickFresh(device, latest)
        val invalid = By.text(
            Pattern.compile("(?s)(Invalid backup file:|File di backup invalido:).*"),
        )
        check(device.waitForFresh(invalid, 15_000))
        val restoreButton = By.clickable(true).hasDescendant(label("Restore", "Ripristina"))
        check(!device.findObject(restoreButton).isEnabled)
    }

    @Test fun localRestorationHasAConfirmedTrackedResultBeforeEnteringNyanime() {
        reset("--ez welcome_backup true")
        check(device.waitForFresh(finalTitle, 30_000))
        clickFresh(device, local)
        val latest = label("LATEST BACKUP", "ULTIMO BACKUP")
        scrollTo(latest)
        clickFresh(device, latest)
        check(device.waitForFresh(label("Backup verified", "Backup verificato"), 15_000))
        val restore = label("Restore", "Ripristina")
        check(device.waitForFresh(restore, 15_000))
        clickFresh(device, restore)
        val apply = label("Apply backup", "Applica backup")
        check(device.waitForFresh(apply, 10_000))
        device.pressBack()
        check(device.waitForFresh(apply, 10_000, exists = false))
        check(device.waitForFresh(restore, 10_000))
        clickFresh(device, restore)
        check(device.waitForFresh(apply, 10_000))
        clickFresh(device, apply)
        check(device.waitForFresh(label("Backup verified", "Backup verificato"), 15_000, exists = false))
        device.findObject(By.scrollable(true))?.scroll(Direction.UP, 0.9f)
        val restored = label("Restore complete", "Ripristino completato")
        check(device.waitForFresh(restored, 45_000))
        device.pressBack()
        check(device.waitForFresh(label("Your backup has been restored", "Il tuo backup è stato ripristinato"), 15_000))
        clickFresh(device, start)
        completeFirstBackup()
        check(device.waitForFresh(By.text("Home"), 30_000))
        check(!device.hasObject(By.text(Pattern.compile("Updated to.*|Aggiornato alla.*"))))
    }

    @Test fun automaticStorageReconcilesAChoiceMadeBeforeTheObserverStarts() {
        reset("--ez welcome_storage_race true")
        check(device.waitForFresh(By.text("STORAGE_READY"), 15_000))
    }
}
