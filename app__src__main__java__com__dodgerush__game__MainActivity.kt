package com.dodgerush.game

import android.app.Activity
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.FrameLayout
import android.widget.TextView

class MainActivity : Activity(), GameView.Listener {

    private lateinit var gameView: GameView
    private lateinit var overlay: View
    private lateinit var titleText: TextView
    private lateinit var infoText: TextView
    private lateinit var btnPlay: Button
    private lateinit var btnContinue: Button
    private lateinit var ads: AdManager

    private var usedContinue = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        gameView = findViewById(R.id.gameView)
        overlay = findViewById(R.id.overlay)
        titleText = findViewById(R.id.titleText)
        infoText = findViewById(R.id.infoText)
        btnPlay = findViewById(R.id.btnPlay)
        btnContinue = findViewById(R.id.btnContinue)

        gameView.listener = this
        gameView.best = getSharedPreferences("game", MODE_PRIVATE).getInt("best", 0)

        ads = AdManager(this)
        ads.init(findViewById<FrameLayout>(R.id.bannerContainer))

        btnPlay.setOnClickListener {
            usedContinue = false
            overlay.visibility = View.GONE
            gameView.startNew()
        }
        btnContinue.setOnClickListener {
            ads.showRewarded {
                usedContinue = true
                overlay.visibility = View.GONE
                gameView.continueAfterReward()
            }
        }
    }

    override fun onGameOver(score: Int) {
        getSharedPreferences("game", MODE_PRIVATE).edit().putInt("best", gameView.best).apply()

        titleText.text = "Game Over"
        infoText.text = "Score: $score\nBest: ${gameView.best}"
        btnPlay.text = "Play again"
        // Offer the rewarded "continue" only once per run and only if an ad is ready.
        btnContinue.visibility = if (!usedContinue && ads.rewardedReady) View.VISIBLE else View.GONE
        overlay.visibility = View.VISIBLE

        ads.maybeShowInterstitial { /* overlay is already visible */ }
    }

    private var pausedMidGame = false

    override fun onPause() {
        super.onPause()
        pausedMidGame = gameView.isRunning
        gameView.pause()
        ads.pause()
    }

    override fun onResume() {
        super.onResume()
        ads.resume()
        // If the player left mid-game, stay paused until they tap Resume.
        if (pausedMidGame) {
            pausedMidGame = false
            titleText.text = "Paused"
            infoText.text = "Tap to resume"
            btnPlay.text = "Resume"
            btnPlay.setOnClickListener {
                overlay.visibility = View.GONE
                gameView.continueAfterReward()
                rebindPlay()
            }
            btnContinue.visibility = View.GONE
            overlay.visibility = View.VISIBLE
        }
    }

    private fun rebindPlay() {
        btnPlay.setOnClickListener {
            usedContinue = false
            overlay.visibility = View.GONE
            gameView.startNew()
        }
    }

    override fun onDestroy() {
        ads.destroy()
        super.onDestroy()
    }
}
