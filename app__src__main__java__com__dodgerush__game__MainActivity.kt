package com.dodgerush.game

import android.app.Activity
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.FrameLayout
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity(), GameView.Listener {

    private lateinit var gameView: GameView
    private lateinit var overlay: View
    private lateinit var titleText: TextView
    private lateinit var infoText: TextView
    private lateinit var btnNext: Button
    private lateinit var btnSound: Button
    private lateinit var ads: AdManager
    private lateinit var sound: Sound

    private val prefs by lazy { getSharedPreferences("game", MODE_PRIVATE) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        gameView = findViewById(R.id.gameView)
        overlay = findViewById(R.id.overlay)
        titleText = findViewById(R.id.titleText)
        infoText = findViewById(R.id.infoText)
        btnNext = findViewById(R.id.btnNext)
        btnSound = findViewById(R.id.btnSound)

        sound = Sound(this)
        sound.enabled = prefs.getBoolean("sound", true)
        updateSoundButton()

        ads = AdManager(this)
        ads.init(findViewById<FrameLayout>(R.id.bannerContainer))

        gameView.sound = sound
        gameView.listener = this
        gameView.startLevel(prefs.getInt("level", 1))

        findViewById<Button>(R.id.btnUndo).setOnClickListener { gameView.undo() }
        findViewById<Button>(R.id.btnRestart).setOnClickListener { gameView.restart() }

        findViewById<Button>(R.id.btnTube).setOnClickListener {
            if (!gameView.canAddTube) {
                Toast.makeText(this, "Extra tube already used on this level", Toast.LENGTH_SHORT).show()
            } else if (!ads.rewardedReady) {
                Toast.makeText(this, "Ad is loading, try again in a moment", Toast.LENGTH_SHORT).show()
            } else {
                ads.showRewarded { gameView.addExtraTube() }
            }
        }

        btnSound.setOnClickListener {
            sound.enabled = !sound.enabled
            prefs.edit().putBoolean("sound", sound.enabled).apply()
            if (sound.enabled) sound.startMusic() else sound.pauseMusic()
            updateSoundButton()
        }

        btnNext.setOnClickListener {
            btnNext.isEnabled = false
            // Full-screen ad is shown every 3rd level (see AdManager).
            ads.maybeShowInterstitial {
                overlay.visibility = View.GONE
                gameView.startLevel(gameView.level + 1)
                btnNext.isEnabled = true
            }
        }
    }

    private fun updateSoundButton() {
        btnSound.text = if (sound.enabled) "Sound: On" else "Sound: Off"
    }

    override fun onLevelComplete(level: Int, moves: Int, colors: Int) {
        prefs.edit().putInt("level", level + 1).apply()
        val stars = when {
            moves <= colors * 3 -> "★★★"
            moves <= colors * 5 -> "★★☆"
            else -> "★☆☆"
        }
        titleText.text = "Level $level complete!"
        infoText.text = "$stars\nMoves: $moves"
        overlay.visibility = View.VISIBLE
    }

    override fun onPause() {
        super.onPause()
        gameView.setRunning(false)
        sound.pauseMusic()
        ads.pause()
    }

    override fun onResume() {
        super.onResume()
        gameView.setRunning(true)
        if (sound.enabled) sound.startMusic()
        ads.resume()
    }

    override fun onDestroy() {
        sound.release()
        ads.destroy()
        super.onDestroy()
    }
}
