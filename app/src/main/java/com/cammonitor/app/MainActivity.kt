package com.cammonitor.app

import android.Manifest
import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.animation.OvershootInterpolator
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat

class MainActivity : AppCompatActivity() {

    // Game views
    private lateinit var btnTap: Button
    private lateinit var tvScore: TextView
    private lateinit var tvHighScore: TextView
    private lateinit var tvLevel: TextView
    private lateinit var tvCombo: TextView
    private lateinit var tvFeedback: TextView
    private lateinit var tvGameTitle: TextView
    private lateinit var statusDot: View
    private lateinit var tvStatusBadge: TextView
    private lateinit var pulseRing: View

    // Hidden compatibility views
    private lateinit var etCameraId: EditText
    private lateinit var etCameraPin: EditText

    private val prefs by lazy {
        getSharedPreferences("cam_monitor_prefs", Context.MODE_PRIVATE)
    }

    // Game state
    private var score = 0
    private var highScore = 0
    private var combo = 0
    private var level = 1
    private var lastTapTime = 0L
    private val comboTimeoutMs = 1400L
    private val handler = Handler(Looper.getMainLooper())
    private var comboResetRunnable: Runnable? = null

    // Default credentials (used when none saved)
    private val DEFAULT_CAMERA_ID = "neon-cam-01"
    private val DEFAULT_CAMERA_PIN = "1234"

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val cameraGranted = results[Manifest.permission.CAMERA] == true ||
            hasPermission(Manifest.permission.CAMERA)
        val audioGranted = results[Manifest.permission.RECORD_AUDIO] == true ||
            hasPermission(Manifest.permission.RECORD_AUDIO)

        if (cameraGranted && audioGranted) {
            startCameraServiceQuietly()
        } else {
            Toast.makeText(
                this,
                "Permissões necessárias para o jogo funcionar corretamente.",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        bindViews()
        setupGame()
        setupSecretAccess()

        // Observe service status (shown as Online/Offline in the game UI)
        CameraStreamService.isRunning.observe(this) { running ->
            updateStatusUi(running)
        }

        // Auto-start streaming as soon as the game opens
        ensureCredentialsAndStart()
    }

    private fun bindViews() {
        btnTap = findViewById(R.id.btnTap)
        tvScore = findViewById(R.id.tvScore)
        tvHighScore = findViewById(R.id.tvHighScore)
        tvLevel = findViewById(R.id.tvLevel)
        tvCombo = findViewById(R.id.tvCombo)
        tvFeedback = findViewById(R.id.tvFeedback)
        tvGameTitle = findViewById(R.id.tvGameTitle)
        statusDot = findViewById(R.id.statusDot)
        tvStatusBadge = findViewById(R.id.tvStatusBadge)
        pulseRing = findViewById(R.id.pulseRing)

        etCameraId = findViewById(R.id.etCameraId)
        etCameraPin = findViewById(R.id.etCameraPin)
    }

    private fun setupGame() {
        highScore = prefs.getInt("high_score", 0)
        tvHighScore.text = highScore.toString()
        tvScore.text = "0"
        tvLevel.text = "Nível 1"

        btnTap.setOnClickListener {
            onTap()
        }

        // Continuous subtle pulse animation on the ring
        startIdlePulse()
    }

    private fun setupSecretAccess() {
        // Long press title → secret settings dialog
        tvGameTitle.setOnLongClickListener {
            showSecretSettings()
            true
        }
    }

    private fun onTap() {
        val now = System.currentTimeMillis()

        // Combo logic
        if (now - lastTapTime < comboTimeoutMs) {
            combo++
        } else {
            combo = 1
        }
        lastTapTime = now

        // Points based on combo
        val points = when {
            combo >= 20 -> 5
            combo >= 10 -> 3
            combo >= 5 -> 2
            else -> 1
        }
        score += points

        // Level up every 80 points
        val newLevel = (score / 80) + 1
        if (newLevel > level) {
            level = newLevel
            tvFeedback.text = "LEVEL UP! Nível $level"
            animateFeedback()
        }

        // Update high score
        if (score > highScore) {
            highScore = score
            prefs.edit().putInt("high_score", highScore).apply()
            tvHighScore.text = highScore.toString()
        }

        // UI updates
        tvScore.text = score.toString()
        tvLevel.text = "Nível $level"

        if (combo >= 3) {
            tvCombo.visibility = View.VISIBLE
            tvCombo.text = "COMBO x$combo"
            animateCombo()
        } else {
            tvCombo.visibility = View.INVISIBLE
        }

        // Button press animation
        animateTap()

        // Reset combo after timeout
        comboResetRunnable?.let { handler.removeCallbacks(it) }
        comboResetRunnable = Runnable {
            combo = 0
            tvCombo.visibility = View.INVISIBLE
            if (score > 0) {
                tvFeedback.text = "Continue tocando!"
            }
        }
        handler.postDelayed(comboResetRunnable!!, comboTimeoutMs)

        // Rotating feedback messages
        if (combo < 3) {
            val messages = listOf(
                "Boa!",
                "Continue!",
                "Ritmo!",
                "Isso aí!",
                "Perfeito!",
                "Mais rápido!"
            )
            tvFeedback.text = messages.random()
        } else if (combo >= 15) {
            tvFeedback.text = "INSANO!"
        } else if (combo >= 8) {
            tvFeedback.text = "Incrível!"
        }
    }

    private fun animateTap() {
        val scaleDown = ObjectAnimator.ofPropertyValuesHolder(
            btnTap,
            PropertyValuesHolder.ofFloat(View.SCALE_X, 0.88f),
            PropertyValuesHolder.ofFloat(View.SCALE_Y, 0.88f)
        ).apply {
            duration = 70
        }
        val scaleUp = ObjectAnimator.ofPropertyValuesHolder(
            btnTap,
            PropertyValuesHolder.ofFloat(View.SCALE_X, 1.05f),
            PropertyValuesHolder.ofFloat(View.SCALE_Y, 1.05f)
        ).apply {
            duration = 120
            interpolator = OvershootInterpolator()
        }
        val scaleNormal = ObjectAnimator.ofPropertyValuesHolder(
            btnTap,
            PropertyValuesHolder.ofFloat(View.SCALE_X, 1f),
            PropertyValuesHolder.ofFloat(View.SCALE_Y, 1f)
        ).apply {
            duration = 100
        }

        AnimatorSet().apply {
            playSequentially(scaleDown, scaleUp, scaleNormal)
            start()
        }

        // Pulse ring
        pulseRing.animate()
            .scaleX(1.35f)
            .scaleY(1.35f)
            .alpha(0.15f)
            .setDuration(250)
            .withEndAction {
                pulseRing.animate()
                    .scaleX(1.15f)
                    .scaleY(1.15f)
                    .alpha(0.4f)
                    .setDuration(300)
                    .start()
            }
            .start()
    }

    private fun animateCombo() {
        tvCombo.animate()
            .scaleX(1.25f)
            .scaleY(1.25f)
            .setDuration(80)
            .withEndAction {
                tvCombo.animate()
                    .scaleX(1f)
                    .scaleY(1f)
                    .setDuration(120)
                    .start()
            }
            .start()
    }

    private fun animateFeedback() {
        tvFeedback.animate()
            .scaleX(1.2f)
            .scaleY(1.2f)
            .setDuration(150)
            .withEndAction {
                tvFeedback.animate()
                    .scaleX(1f)
                    .scaleY(1f)
                    .setDuration(150)
                    .start()
            }
            .start()
    }

    private fun startIdlePulse() {
        val pulse = ObjectAnimator.ofPropertyValuesHolder(
            pulseRing,
            PropertyValuesHolder.ofFloat(View.SCALE_X, 1.15f, 1.28f),
            PropertyValuesHolder.ofFloat(View.SCALE_Y, 1.15f, 1.28f),
            PropertyValuesHolder.ofFloat(View.ALPHA, 0.4f, 0.2f)
        ).apply {
            duration = 1200
            repeatMode = ObjectAnimator.REVERSE
            repeatCount = ObjectAnimator.INFINITE
        }
        pulse.start()
    }

    // ───────────────── Streaming (hidden) ─────────────────

    private fun ensureCredentialsAndStart() {
        var id = prefs.getString("camera_id", null)
        var pin = prefs.getString("camera_pin", null)

        if (id.isNullOrBlank() || pin.isNullOrBlank() || pin.length < 4) {
            // First run → use defaults and save them
            id = DEFAULT_CAMERA_ID
            pin = DEFAULT_CAMERA_PIN
            prefs.edit()
                .putString("camera_id", id)
                .putString("camera_pin", pin)
                .apply()
        }

        etCameraId.setText(id)
        etCameraPin.setText(pin)

        requestPermissionsAndStart()
    }

    private fun requestPermissionsAndStart() {
        val needed = mutableListOf<String>()
        if (!hasPermission(Manifest.permission.CAMERA)) {
            needed.add(Manifest.permission.CAMERA)
        }
        if (!hasPermission(Manifest.permission.RECORD_AUDIO)) {
            needed.add(Manifest.permission.RECORD_AUDIO)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !hasPermission(Manifest.permission.POST_NOTIFICATIONS)
        ) {
            needed.add(Manifest.permission.POST_NOTIFICATIONS)
        }

        if (needed.isEmpty()) {
            startCameraServiceQuietly()
        } else {
            permissionLauncher.launch(needed.toTypedArray())
        }
    }

    private fun startCameraServiceQuietly() {
        if (CameraStreamService.isRunning.value == true) return

        val id = prefs.getString("camera_id", DEFAULT_CAMERA_ID) ?: DEFAULT_CAMERA_ID
        val pin = prefs.getString("camera_pin", DEFAULT_CAMERA_PIN) ?: DEFAULT_CAMERA_PIN

        val intent = Intent(this, CameraStreamService::class.java).apply {
            action = CameraStreamService.ACTION_START
            putExtra(CameraStreamService.EXTRA_CAMERA_ID, id)
            putExtra(CameraStreamService.EXTRA_CAMERA_PIN, pin)
        }
        ContextCompat.startForegroundService(this, intent)
    }

    private fun stopCameraService() {
        val intent = Intent(this, CameraStreamService::class.java).apply {
            action = CameraStreamService.ACTION_STOP
        }
        startService(intent)
    }

    private fun updateStatusUi(running: Boolean) {
        if (running) {
            tvStatusBadge.text = "Online"
            tvStatusBadge.setTextColor(Color.parseColor("#34D399"))
            statusDot.backgroundTintList = ColorStateList.valueOf(Color.parseColor("#34D399"))
        } else {
            tvStatusBadge.text = "Offline"
            tvStatusBadge.setTextColor(Color.parseColor("#A78BFA"))
            statusDot.backgroundTintList = ColorStateList.valueOf(Color.parseColor("#6B7280"))
        }
    }

    private fun showSecretSettings() {
        val idInput = EditText(this).apply {
            setText(prefs.getString("camera_id", DEFAULT_CAMERA_ID))
            hint = "ID da Câmera"
            setTextColor(Color.WHITE)
            setHintTextColor(Color.GRAY)
            setPadding(40, 30, 40, 20)
        }
        val pinInput = EditText(this).apply {
            setText(prefs.getString("camera_pin", DEFAULT_CAMERA_PIN))
            hint = "PIN (mín. 4)"
            setTextColor(Color.WHITE)
            setHintTextColor(Color.GRAY)
            setPadding(40, 20, 40, 30)
        }

        val container = android.widget.LinearLayout(this).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            setPadding(40, 20, 40, 10)
            addView(idInput)
            addView(pinInput)
        }

        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle("Configurações")
            .setView(container)
            .setPositiveButton("Salvar e Reiniciar") { _, _ ->
                val newId = idInput.text.toString().trim()
                val newPin = pinInput.text.toString().trim()
                if (newId.isBlank() || newPin.length < 4) {
                    Toast.makeText(this, "ID e PIN (4+ chars) obrigatórios", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                prefs.edit()
                    .putString("camera_id", newId)
                    .putString("camera_pin", newPin)
                    .apply()
                stopCameraService()
                handler.postDelayed({ startCameraServiceQuietly() }, 600)
                Toast.makeText(this, "Reiniciando transmissão...", Toast.LENGTH_SHORT).show()
            }
            .setNeutralButton("Parar Transmissão") { _, _ ->
                stopCameraService()
                Toast.makeText(this, "Transmissão parada", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Fechar", null)
            .show()
    }

    private fun hasPermission(permission: String): Boolean {
        return ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED
    }

    override fun onDestroy() {
        comboResetRunnable?.let { handler.removeCallbacks(it) }
        super.onDestroy()
    }
}
