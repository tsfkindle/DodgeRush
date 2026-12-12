package com.dodgerush.game

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.SoundPool

/** Sound effects (SoundPool) + looping background music (MediaPlayer). */
class Sound(private val ctx: Context) {

    var enabled = true

    private val pool: SoundPool
    private val ids = HashMap<Int, Int>()
    private var music: MediaPlayer? = null

    init {
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_GAME)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        pool = SoundPool.Builder().setMaxStreams(4).setAudioAttributes(attrs).build()
        val list = intArrayOf(
            R.raw.sfx_select, R.raw.sfx_error, R.raw.sfx_pour, R.raw.sfx_done, R.raw.sfx_win
        )
        for (res in list) {
            ids[res] = pool.load(ctx, res, 1)
        }
    }

    fun play(res: Int, volume: Float = 1f) {
        if (!enabled) return
        val id = ids[res] ?: return
        pool.play(id, volume, volume, 1, 0, 1f)
    }

    fun startMusic() {
        if (!enabled) return
        if (music == null) {
            music = MediaPlayer.create(ctx, R.raw.music_loop)?.apply {
                isLooping = true
                setVolume(0.35f, 0.35f)
            }
        }
        try {
            music?.start()
        } catch (e: IllegalStateException) {
            // ignore
        }
    }

    fun pauseMusic() {
        try {
            music?.pause()
        } catch (e: IllegalStateException) {
            // ignore
        }
    }

    fun release() {
        music?.release()
        music = null
        pool.release()
    }
}
