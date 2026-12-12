package com.example.core

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import com.example.R

class LudoSoundEngine(context: Context) {

    private var soundPool: SoundPool? = null
    private var diceRollId: Int = 0
    private var tokenStepId: Int = 0
    private var tokenOutId: Int = 0
    private var captureId: Int = 0
    private var tokenHomeId: Int = 0
    private var turnAlertId: Int = 0
    private var winFanfareId: Int = 0

    init {
        runCatching {
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            val pool = SoundPool.Builder()
                .setMaxStreams(6)
                .setAudioAttributes(attrs)
                .build()
            diceRollId = pool.load(context, R.raw.ludo_dice_roll, 1)
            tokenStepId = pool.load(context, R.raw.ludo_token_step, 1)
            tokenOutId = pool.load(context, R.raw.ludo_token_out, 1)
            captureId = pool.load(context, R.raw.ludo_capture, 1)
            tokenHomeId = pool.load(context, R.raw.ludo_token_home, 1)
            turnAlertId = pool.load(context, R.raw.ludo_turn_alert, 1)
            winFanfareId = pool.load(context, R.raw.ludo_win_fanfare, 1)
            soundPool = pool
        }
    }

    fun playDiceRoll() = play(diceRollId, volume = 0.95f)
    fun playTokenStep() = play(tokenStepId, volume = 0.85f)
    fun playTokenOut() = play(tokenOutId, volume = 0.95f)
    fun playCapture() = play(captureId, volume = 1.0f)
    fun playTokenHome() = play(tokenHomeId, volume = 1.0f)
    fun playYourTurn() = play(turnAlertId, volume = 0.70f)
    fun playWinFanfare() = play(winFanfareId, volume = 1.0f)

    private fun play(soundId: Int, volume: Float) {
        if (soundId == 0) return
        runCatching {
            soundPool?.play(soundId, volume, volume, 1, 0, 1.0f)
        }
    }

    fun release() {
        runCatching {
            soundPool?.release()
        }
        soundPool = null
    }
}
