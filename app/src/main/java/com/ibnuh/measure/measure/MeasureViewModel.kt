package com.ibnuh.measure.measure

import android.app.Activity
import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import com.google.ar.core.ArCoreApk
import com.google.ar.core.ArCoreApk.Availability
import com.google.ar.core.exceptions.CameraNotAvailableException
import com.google.ar.core.exceptions.FatalException
import com.google.ar.core.exceptions.UnavailableDeviceNotCompatibleException
import com.google.ar.core.exceptions.UnavailableException
import com.google.ar.core.exceptions.UnavailableUserDeclinedInstallationException
import com.ibnuh.measure.ar.ArMeasurer
import com.ibnuh.measure.saved.SavedStore
import com.ibnuh.measure.settings.SettingsStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class Setup { CHECKING, NEEDS_ARCORE, UNSUPPORTED, FAILED, READY }

class MeasureViewModel(app: Application) : AndroidViewModel(app) {
    val settings = SettingsStore(app)
    val saved = SavedStore(app)

    private val _setup = MutableStateFlow(Setup.CHECKING)
    val setup = _setup.asStateFlow()

    val measurer = ArMeasurer(app, onFailure = { _setup.value = Setup.FAILED })

    /** Checks that ARCore can run here. Installing it is only offered, never started unasked. */
    fun checkArCore() {
        if (_setup.value == Setup.READY) return
        ArCoreApk.getInstance().checkAvailabilityAsync(getApplication()) { availability ->
            _setup.value = when (availability) {
                Availability.SUPPORTED_INSTALLED -> Setup.READY
                Availability.SUPPORTED_NOT_INSTALLED, Availability.SUPPORTED_APK_TOO_OLD -> Setup.NEEDS_ARCORE
                Availability.UNSUPPORTED_DEVICE_NOT_CAPABLE -> Setup.UNSUPPORTED
                else -> Setup.FAILED
            }
        }
    }

    fun installArCore(activity: Activity) = guarded {
        val result = ArCoreApk.getInstance().requestInstall(activity, true)
        // Otherwise the store opens, and checkArCore runs again when the user comes back.
        if (result == ArCoreApk.InstallStatus.INSTALLED) _setup.value = Setup.READY
    }

    fun retry() {
        _setup.value = Setup.CHECKING
        checkArCore()
    }

    /** Returns whether the AR session is running. */
    fun resumeMeasuring(): Boolean = guarded { measurer.resume(settings.settings.value.autofocus) }

    private fun guarded(block: () -> Unit): Boolean = try {
        block()
        true
    } catch (e: UnavailableException) {
        Log.w(TAG, "ARCore is unavailable", e)
        _setup.value = when (e) {
            is UnavailableDeviceNotCompatibleException -> Setup.UNSUPPORTED
            is UnavailableUserDeclinedInstallationException -> Setup.NEEDS_ARCORE
            else -> Setup.FAILED
        }
        false
    } catch (e: CameraNotAvailableException) {
        Log.w(TAG, "The camera is in use", e)
        _setup.value = Setup.FAILED
        false
    } catch (e: FatalException) {
        // Unchecked. ARCore throws it when the phone's camera does not work as it expects.
        Log.e(TAG, "ARCore failed", e)
        _setup.value = Setup.FAILED
        false
    }

    override fun onCleared() = measurer.close()

    private companion object {
        const val TAG = "MeasureViewModel"
    }
}
