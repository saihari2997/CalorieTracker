package com.hari.calorietracker

import android.graphics.Color
import android.os.Bundle
import android.widget.EditText
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.ViewModelProvider
import com.google.android.material.button.MaterialButton
import com.google.android.material.progressindicator.CircularProgressIndicator

class MainActivity : AppCompatActivity() {

    private lateinit var viewModel: CalorieViewModel

    // UI Element Variables
    private lateinit var targetCalInput: EditText
    private lateinit var burnRateInput: EditText
    private lateinit var calRemainingText: TextView
    private lateinit var calBurntText: TextView
    private lateinit var fatBurntText: TextView
    private lateinit var timeRemainingText: TextView
    private lateinit var progressRing: CircularProgressIndicator
    private lateinit var toggleBtn: MaterialButton
    private lateinit var resetBtn: MaterialButton

    private lateinit var calRemainingLabel: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        // 1. Initialize the Logic Engine
        viewModel = ViewModelProvider(this)[CalorieViewModel::class.java]

        // 2. Link Kotlin code to your XML layout (like document.getElementById)
        targetCalInput = findViewById(R.id.target_cal_input)
        burnRateInput = findViewById(R.id.burn_rate_input)
        calRemainingText = findViewById(R.id.cal_remaining_text)
        calBurntText = findViewById(R.id.cal_burnt_text)
        fatBurntText = findViewById(R.id.fat_burnt_text)
        timeRemainingText = findViewById(R.id.time_remaining_text)
        progressRing = findViewById(R.id.progress_ring)
        toggleBtn = findViewById(R.id.toggle_btn)
        resetBtn = findViewById(R.id.reset_btn)
        calRemainingLabel = findViewById(R.id.cal_remaining_label)

        // 3. Listen to Data Changes
        setupObservers()

        // 4. Listen to Button Clicks
        setupClickListeners()
    }

    private fun setupObservers() {
        // This block runs automatically every time caloriesBurnt changes in the ViewModel
        viewModel.caloriesBurnt.observe(this) { burnt ->
            val target = viewModel.targetCalories.value ?: 500f
            val remaining = Math.max(0f, target - burnt)

            calBurntText.text = String.format("%.2f burnt", burnt)
            calRemainingText.text = String.format("%.2f", remaining)

            // ---> NEW CODE ADDED HERE <---
            // Calculate percentage left safely (avoid dividing by zero)
            //-val percentLeft = if (target > 0) (remaining / target) * 100 else 0f
            val percentBurntProgress = if (target > 0) (burnt / target) * 100 else 0f
            // Update the label dynamically to show the percentage
            //-calRemainingLabel.text = String.format("CAL REMAINING (%.1f%%)", percentLeft)
            //-calBurntText.text = String.format("%.1f burnt (%.3f%%)", burnt, percentBurntProgress)
            calBurntText.text = String.format("burned - %.3f%%",percentBurntProgress)

            calRemainingLabel.text = "CAL REMAINING"
            // ------------------------------

            // Calculate fat burnt (1g = 7.7 cal)
            val fatBurnt = burnt / 7.7f
            fatBurntText.text = String.format("%.2f g fat", fatBurnt)

            // Update the circular ring.
            // 100 means full ring. We want it to recede as you burn calories.
            val percentBurnt = (burnt / target) * 100
            val ringProgress = 100 - percentBurnt.toInt()
            progressRing.progress = Math.max(0, ringProgress)

            updateTimeRemaining(remaining)
        }

        // This block updates the Start/Pause button UI
        viewModel.isRunning.observe(this) { isRunning ->
            if (isRunning) {
                toggleBtn.text = "Pause"
                toggleBtn.setBackgroundColor(Color.parseColor("#302b63")) // Dark secondary color
            } else {
                toggleBtn.text = "Start"
                toggleBtn.setBackgroundColor(Color.parseColor("#FF416C")) // Primary pink
            }
        }
    }

    private fun setupClickListeners() {
        toggleBtn.setOnClickListener {
            // Grab the current numbers typed in the boxes
            val targetStr = targetCalInput.text.toString()
            val burnStr = burnRateInput.text.toString()

            if (targetStr.isNotEmpty()) viewModel.updateTarget(targetStr.toFloat())
            if (burnStr.isNotEmpty()) viewModel.updateBurnRate(burnStr.toFloat())

            // Start or pause the coroutine loop
            viewModel.toggleTimer()
        }

        resetBtn.setOnClickListener {
            viewModel.resetTimer()
            progressRing.progress = 100
        }
    }

    private fun updateTimeRemaining(remainingCals: Float) {
        val rate = viewModel.burnRate.value ?: 1.02f
        if (remainingCals > 0 && rate > 0) {
            val minutesLeft = remainingCals / rate
            val hours = (minutesLeft / 60).toInt()
            val minutes = (minutesLeft % 60).toInt()
            val seconds = ((minutesLeft * 60) % 60).toInt()

            if (hours > 0) {
                timeRemainingText.text = "${hours}h ${minutes}m left"
            } else if (minutes > 0) {
                timeRemainingText.text = "${minutes}m ${seconds}s left"
            } else {
                timeRemainingText.text = "${seconds}s left"
            }
        } else {
            timeRemainingText.text = "0s left"
        }
    }

    override fun onPause() {
        super.onPause()
        // 1. Open the local storage file
        val prefs = getSharedPreferences("CaloriePrefs", MODE_PRIVATE)

        // 2. Check if the timer was actually running before we close
        val wasActuallyRunning = viewModel.isRunning.value ?: false

        // 3. Save all current values and the exact timestamp
        prefs.edit().apply {
            putFloat("TARGET_CALS", viewModel.targetCalories.value ?: 500f)
            putFloat("BURN_RATE", viewModel.burnRate.value ?: 1.02f)
            putFloat("CALORIES_BURNT", viewModel.caloriesBurnt.value ?: 0f)
            putBoolean("IS_RUNNING", wasActuallyRunning)
            putLong("LAST_SAVED_TIME", System.currentTimeMillis())
            apply() // Save to disk
        }

        // 4. Force pause the background loop so it doesn't drain battery while hidden
        viewModel.pauseTimer()
    }

    override fun onResume() {
        super.onResume()
        // 1. Open the local storage file
        val prefs = getSharedPreferences("CaloriePrefs", MODE_PRIVATE)

        // 2. Read the saved values
        val savedTarget = prefs.getFloat("TARGET_CALS", 500f)
        val savedBurnRate = prefs.getFloat("BURN_RATE", 1.02f)
        var savedBurnt = prefs.getFloat("CALORIES_BURNT", 0f)
        val wasRunning = prefs.getBoolean("IS_RUNNING", false)
        val lastSavedTime = prefs.getLong("LAST_SAVED_TIME", 0L)

        // 3. The Math: If it was running, calculate the time gap
        if (wasRunning && lastSavedTime > 0L) {
            val currentTime = System.currentTimeMillis()
            val timeDeltaMs = currentTime - lastSavedTime

            // Convert milliseconds to minutes, multiply by burn rate
            val calPerMs = savedBurnRate / (60f * 1000f)
            savedBurnt += (timeDeltaMs * calPerMs)

            // Make sure we didn't burn past the target while away
            if (savedBurnt >= savedTarget) {
                savedBurnt = savedTarget
            }
        }

        // 4. Push the updated values back into the UI and Logic Engine
        targetCalInput.setText(savedTarget.toInt().toString())
        burnRateInput.setText(savedBurnRate.toString())

        viewModel.updateTarget(savedTarget)
        viewModel.updateBurnRate(savedBurnRate)
        viewModel.caloriesBurnt.value = savedBurnt

        // 5. If it was running when we left, start the visual loop again
        if (wasRunning && savedBurnt < savedTarget) {
            viewModel.startTimer()
        }
    }
}