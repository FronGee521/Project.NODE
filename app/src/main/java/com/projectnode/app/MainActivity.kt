package com.projectnode.app

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlin.math.abs
import kotlin.math.sqrt

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = android.graphics.Color.BLACK
        window.navigationBarColor = android.graphics.Color.BLACK
        window.decorView.systemUiVisibility = 0

        setContent {
            val vm: NodeViewModel = viewModel()
            val state by vm.state.collectAsState()
            val context = LocalContext.current
            val lifecycleOwner = LocalLifecycleOwner.current

            DisposableEffect(context, lifecycleOwner, state.motionEnabled) {
                val manager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
                val accelerometer = manager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
                val gyroscope = manager.getDefaultSensor(Sensor.TYPE_GYROSCOPE)
                var lastShakeAt = 0L
                var lastTiltAt = 0L
                var lastGyroTimestamp = 0L
                var lastGyroCommitAt = 0L
                var pendingRotation = 0f

                val listener = object : SensorEventListener {
                    override fun onSensorChanged(event: SensorEvent) {
                        if (!state.motionEnabled) return
                        val now = System.currentTimeMillis()
                        when (event.sensor.type) {
                            Sensor.TYPE_ACCELEROMETER -> {
                                if (now - lastTiltAt >= 90L) {
                                    lastTiltAt = now
                                    vm.setTilt(event.values[0] * 1.7f)
                                }
                                val magnitude = sqrt(
                                    event.values[0] * event.values[0] +
                                        event.values[1] * event.values[1] +
                                        event.values[2] * event.values[2]
                                )
                                if (magnitude > 19.5f && now - lastShakeAt > 1_800L) {
                                    lastShakeAt = now
                                    vm.shakeClean()
                                }
                            }
                            Sensor.TYPE_GYROSCOPE -> {
                                val timestamp = event.timestamp
                                if (lastGyroTimestamp != 0L) {
                                    val deltaSeconds = ((timestamp - lastGyroTimestamp) / 1_000_000_000f).coerceIn(0f, .12f)
                                    val degrees = event.values[2] * deltaSeconds * 57.2958f
                                    pendingRotation += degrees
                                    if (now - lastGyroCommitAt >= 160L && abs(pendingRotation) >= .35f) {
                                        vm.rotateByGyroscope(pendingRotation)
                                        pendingRotation = 0f
                                        lastGyroCommitAt = now
                                    }
                                }
                                lastGyroTimestamp = timestamp
                            }
                        }
                    }

                    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
                }

                val observer = LifecycleEventObserver { _, event ->
                    when (event) {
                        Lifecycle.Event.ON_RESUME -> {
                            vm.onAppForeground()
                            if (state.motionEnabled) {
                                accelerometer?.let { manager.registerListener(listener, it, SensorManager.SENSOR_DELAY_GAME) }
                                gyroscope?.let { manager.registerListener(listener, it, SensorManager.SENSOR_DELAY_GAME) }
                            }
                        }
                        Lifecycle.Event.ON_PAUSE -> {
                            vm.onAppBackground()
                            manager.unregisterListener(listener)
                        }
                        else -> Unit
                    }
                }
                // LifecycleRegistry immediately synchronizes a newly added observer to the current state.
                lifecycleOwner.lifecycle.addObserver(observer)

                onDispose {
                    lifecycleOwner.lifecycle.removeObserver(observer)
                    manager.unregisterListener(listener)
                }
            }

            NodeApp(state = state, vm = vm)
        }
    }

}
