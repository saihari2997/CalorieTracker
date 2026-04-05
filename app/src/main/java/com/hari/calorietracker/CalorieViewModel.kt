package com.hari.calorietracker

import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class CalorieViewModel : ViewModel() {

    // LiveData acts like a live wire. When these values change, the UI will automatically update.
    val targetCalories = MutableLiveData(500f)
    val burnRate = MutableLiveData(1.02f)
    val caloriesBurnt = MutableLiveData(0f)
    val isRunning = MutableLiveData(false)

    private var timerJob: Job? = null
    private var lastTime = 0L

    fun toggleTimer() {
        if (isRunning.value == true) {
            pauseTimer()
        } else {
            startTimer()
        }
    }

    fun startTimer() {
        val target = targetCalories.value ?: 500f
        if ((caloriesBurnt.value ?: 0f) >= target) return

        isRunning.value = true
        lastTime = System.currentTimeMillis()

        // This is the Android equivalent of your JS requestAnimationFrame loop
        timerJob = viewModelScope.launch {
            while (isRunning.value == true) {
                delay(50) // Pause for 50 milliseconds so we don't freeze the app

                val currentTime = System.currentTimeMillis()
                val deltaTimeMs = currentTime - lastTime

                val currentRate = burnRate.value ?: 1.02f
                val calPerMs = currentRate / (60f * 1000f) // Calculate calories per millisecond

                var currentBurnt = caloriesBurnt.value ?: 0f
                currentBurnt += (deltaTimeMs * calPerMs)

                // Cap it at the target
                if (currentBurnt >= target) {
                    currentBurnt = target
                    isRunning.value = false
                }

                caloriesBurnt.value = currentBurnt
                lastTime = currentTime
            }
        }
    }

    fun pauseTimer() {
        isRunning.value = false
        timerJob?.cancel() // Stops the loop
    }

    fun resetTimer() {
        pauseTimer()
        caloriesBurnt.value = 0f
    }

    // Functions to update values when user types in the input boxes
    fun updateTarget(newTarget: Float) {
        targetCalories.value = newTarget
    }

    fun updateBurnRate(newRate: Float) {
        burnRate.value = newRate
    }
}