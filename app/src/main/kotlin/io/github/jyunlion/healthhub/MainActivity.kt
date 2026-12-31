package io.github.jyunlion.healthhub

import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.WindowManager.LayoutParams
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.activity.result.contract.ActivityResultContracts.TakePicture
import androidx.activity.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import io.github.jyunlion.healthhub.backup.BackupStep
import io.github.jyunlion.healthhub.backup.BackupViewModel
import io.github.jyunlion.healthhub.backup.RestartNotice
import io.github.jyunlion.healthhub.backup.SystemBackupDocuments
import io.github.jyunlion.healthhub.estimate.EstimateViewModel
import io.github.jyunlion.healthhub.garmin.GarminViewModel
import io.github.jyunlion.healthhub.healthconnect.HealthConnectViewModel
import io.github.jyunlion.healthhub.journal.JournalApp
import io.github.jyunlion.healthhub.journal.JournalViewModel
import io.github.jyunlion.healthhub.lock.LockGate
import io.github.jyunlion.healthhub.lock.SystemDeviceAuthenticator
import io.github.jyunlion.healthhub.pattern.PatternViewModel
import io.github.jyunlion.healthhub.product.ScanViewModel
import io.github.jyunlion.healthhub.review.ReviewViewModel
import io.github.jyunlion.healthhub.settings.SettingsScreen
import io.github.jyunlion.healthhub.trend.TrendViewModel
import io.github.jyunlion.healthhub.ui.HealthHubTheme
import io.github.jyunlion.healthhub.weight.WeightViewModel
import java.time.LocalDate
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val journal: JournalViewModel by viewModels {
        viewModelFactory {
            initializer {
                val app = application as HealthHubApp
                JournalViewModel(app.journalRepository, app.syncedRepository, app.weightRepository, foodTable = app.foodTable, garminKeyEnds = app.garminSync.keyEnds)
            }
        }
    }

    private val weights: WeightViewModel by viewModels {
        viewModelFactory {
            initializer { WeightViewModel((application as HealthHubApp).weightRepository) }
        }
    }

    private val trends: TrendViewModel by viewModels {
        viewModelFactory {
            initializer {
                val app = application as HealthHubApp
                TrendViewModel(app.journalRepository, app.syncedRepository, app.weightRepository)
            }
        }
    }

    private val garmin: GarminViewModel by viewModels {
        viewModelFactory {
            initializer {
                val app = application as HealthHubApp
                GarminViewModel(app.garminSync, app.syncedRepository)
            }
        }
    }

    private val healthConnect: HealthConnectViewModel by viewModels {
        viewModelFactory {
            initializer {
                val app = application as HealthHubApp
                HealthConnectViewModel(app.healthConnectSync, app.syncedRepository)
            }
        }
    }

    private val patterns: PatternViewModel by viewModels {
        viewModelFactory {
            initializer {
                val app = application as HealthHubApp
                PatternViewModel(app.journalRepository, app.syncedRepository)
            }
        }
    }

    private val reviews: ReviewViewModel by viewModels {
        viewModelFactory {
            initializer {
                val app = application as HealthHubApp
                ReviewViewModel(app.journalRepository, app.syncedRepository, app.weightRepository)
            }
        }
    }

    private val backup: BackupViewModel by viewModels {
        viewModelFactory {
            initializer {
                val app = application as HealthHubApp
                BackupViewModel(app.backupStore, SystemBackupDocuments(app.contentResolver), app.exportLog, app::forgetEverything)
            }
        }
    }

    private val estimates: EstimateViewModel by viewModels {
        viewModelFactory {
            initializer {
                val app = application as HealthHubApp
                EstimateViewModel(app.estimateKeys, app.mealEstimator, app.mealPhotos)
            }
        }
    }

    private val scans: ScanViewModel by viewModels {
        viewModelFactory {
            initializer {
                val app = application as HealthHubApp
                ScanViewModel(app.journalRepository, app.productLookup, app.productSettings)
            }
        }
    }

    private val photos by lazy { (application as HealthHubApp).mealPhotos }

    private val takePhoto = registerForActivityResult(TakePicture()) { taken ->
        val photo = photos.takenPhoto()
        if (taken && photo != null) {
            estimates.estimatePhoto(photo)
        } else {
            photos.discardTaken()
            estimates.photoMissed()
        }
    }

    private val pickPhoto = registerForActivityResult(PickVisualMedia()) { photo ->
        if (photo != null) estimates.estimatePhoto(photo) else estimates.photoMissed()
    }

    private val createBackup = registerForActivityResult(CreateDocument(BACKUP_TYPE)) { backup.exportTo(it) }

    private val pickBackup = registerForActivityResult(OpenDocument()) { backup.restoreFrom(it) }

    private val home by lazy { (application as HealthHubApp).homeDisplay }

    private val lock by lazy { (application as HealthHubApp).appLock }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        val authenticator = SystemDeviceAuthenticator(this)
        lifecycleScope.launch {
            lock.enabled.collect { enabled ->
                window.setFlags(if (enabled) LayoutParams.FLAG_SECURE else 0, LayoutParams.FLAG_SECURE)
            }
        }
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                backup.step.collect { step ->
                    if (step is BackupStep.ChoosingPlace && !step.requested) chooseBackupPlace()
                    if (step is BackupStep.Restarting) restart(step.notice)
                }
            }
        }
        if (savedInstanceState == null) showRestartNotice()
        setContent {
            HealthHubTheme {
                LockGate(lock, authenticator) {
                    JournalApp(journal, weights, trends, patterns, reviews, home, estimates, scans, ::scanBarcode, ::takeMealPhoto, ::pickMealPhoto) { modifier ->
                        SettingsScreen(
                            garmin = garmin,
                            healthConnect = healthConnect,
                            estimates = estimates,
                            products = (application as HealthHubApp).productSettings,
                            home = home,
                            reminder = (application as HealthHubApp).eveningReminder,
                            lock = lock,
                            authenticator = authenticator,
                            backup = backup,
                            onPickBackup = ::chooseBackup,
                            modifier = modifier,
                        )
                    }
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        lock.returned()
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) lock.left()
    }

    override fun onResume() {
        super.onResume()
        journal.refreshDate()
        garmin.syncIfStale()
        healthConnect.syncIfStale()
    }

    private fun chooseBackupPlace() {
        backup.placeRequested()
        try {
            createBackup.launch(getString(R.string.backup_file_name, LocalDate.now().toString()))
        } catch (_: ActivityNotFoundException) {
            backup.exportTo(null)
        }
    }

    private fun chooseBackup() {
        try {
            pickBackup.launch(arrayOf("*/*"))
        } catch (_: ActivityNotFoundException) {
            return
        }
    }

    private fun scanBarcode() {
        val formats = GmsBarcodeScannerOptions.Builder()
            .setBarcodeFormats(Barcode.FORMAT_EAN_13, Barcode.FORMAT_EAN_8, Barcode.FORMAT_UPC_A)
            .build()
        GmsBarcodeScanning.getClient(this, formats).startScan()
            .addOnSuccessListener { scans.scanned(it.rawValue.orEmpty()) }
            .addOnFailureListener { scans.typeInstead() }
    }

    private fun takeMealPhoto() {
        try {
            takePhoto.launch(photos.placeForCamera())
        } catch (_: ActivityNotFoundException) {
            pickMealPhoto()
        }
    }

    private fun pickMealPhoto() {
        try {
            pickPhoto.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly))
        } catch (_: ActivityNotFoundException) {
            return
        }
    }

    private fun restart(notice: RestartNotice) {
        startActivity(Intent.makeRestartActivityTask(componentName).putExtra(NOTICE, notice.name))
        Runtime.getRuntime().exit(0)
    }

    private fun showRestartNotice() {
        val text = when (intent.getStringExtra(NOTICE)) {
            RestartNotice.RESTORED.name -> R.string.restore_done
            RestartNotice.DELETED.name -> R.string.delete_done
            else -> return
        }
        Toast.makeText(this, text, Toast.LENGTH_LONG).show()
    }

    private companion object {
        const val BACKUP_TYPE = "application/octet-stream"
        const val NOTICE = "notice"
    }
}
