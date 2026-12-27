package com.manyi.lianzhouftp.ui.widget

import android.content.Context
import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.SeekBar
import androidx.core.content.ContextCompat
import com.manyi.lianzhouftp.R
import com.manyi.lianzhouftp.ui.design.color
import com.manyi.lianzhouftp.ui.design.colorState
import com.manyi.lianzhouftp.ui.design.dp
import com.manyi.lianzhouftp.ui.design.iconButton
import com.manyi.lianzhouftp.ui.design.image
import com.manyi.lianzhouftp.ui.design.roundedBg
import com.manyi.lianzhouftp.ui.design.textView
import com.manyi.lianzhouftp.util.Formatters
import java.io.File

class AudioPreviewView(context: Context, private val file: File, private val displayName: String) : LinearLayout(context) {
    private val handler = Handler(Looper.getMainLooper())
    private var player: MediaPlayer? = null
    private var prepared = false
    private lateinit var seekBar: SeekBar
    private lateinit var playButton: com.google.android.material.button.MaterialButton
    private lateinit var current: android.widget.TextView
    private lateinit var duration: android.widget.TextView
    private val ticker = object : Runnable {
        override fun run() {
            updateProgress()
            handler.postDelayed(this, 500)
        }
    }

    init {
        orientation = VERTICAL
        gravity = Gravity.CENTER
        setPadding(context.dp(24), context.dp(20), context.dp(24), context.dp(20))
        val cover = LinearLayout(context).apply {
            orientation = VERTICAL
            gravity = Gravity.CENTER
            background = roundedBg(context.color(R.color.weilian_primary_container), 28f)
            layoutParams = LayoutParams(context.dp(148), context.dp(148))
        }
        cover.addView(image(R.drawable.ic_file, 52, R.color.weilian_primary), LayoutParams(context.dp(52), context.dp(52)).apply {
            gravity = Gravity.CENTER
        })
        addView(cover)
        addView(context.textView(displayName, 16f, R.color.weilian_on_surface, true).apply {
            gravity = Gravity.CENTER
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
        }, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = context.dp(20)
        })
        addView(context.textView("音频预览", 11.5f, R.color.weilian_on_surface_variant).apply {
            gravity = Gravity.CENTER
            setPadding(0, context.dp(5), 0, 0)
        })
        seekBar = SeekBar(context).apply {
            progressTintList = colorState(R.color.weilian_primary)
            thumbTintList = colorState(R.color.weilian_primary)
            progressBackgroundTintList = colorState(R.color.weilian_primary_container)
            layoutParams = LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = context.dp(18)
            }
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    if (fromUser) current.text = Formatters.duration(progress.toLong())
                }
                override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
                override fun onStopTrackingTouch(seekBar: SeekBar?) {
                    player?.let { if (prepared) it.seekTo(seekBar?.progress ?: 0) }
                }
            })
        }
        addView(seekBar)
        val times = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        current = context.textView("00:00", 10.5f, R.color.weilian_on_surface_variant)
        duration = context.textView("00:00", 10.5f, R.color.weilian_on_surface_variant)
        times.addView(current, LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        times.addView(duration)
        addView(times)
        playButton = iconButton(R.drawable.ic_play, R.color.weilian_on_primary, background = false).apply {
            backgroundTintList = colorState(R.color.weilian_primary)
            iconSize = context.dp(30)
            minWidth = context.dp(64)
            minHeight = context.dp(64)
            layoutParams = LayoutParams(context.dp(64), context.dp(64)).apply {
                gravity = Gravity.CENTER
                topMargin = context.dp(18)
            }
            setOnClickListener { toggle() }
        }
        addView(playButton)
        prepare()
    }

    private fun prepare() {
        try {
            player = MediaPlayer().apply {
                setDataSource(file.absolutePath)
                setOnPreparedListener {
                    prepared = true
                    this@AudioPreviewView.duration.text = Formatters.duration(it.duration.toLong())
                    seekBar.max = it.duration
                    handler.post(ticker)
                }
                setOnCompletionListener {
                    playButton.setIconResource(R.drawable.ic_play)
                    seekBar.progress = 0
                    this@AudioPreviewView.current.text = "00:00"
                }
                setOnErrorListener { _, _, _ ->
                    this@AudioPreviewView.duration.text = "无法播放"
                    playButton.isEnabled = false
                    true
                }
                prepareAsync()
            }
        } catch (t: Throwable) {
            duration.text = "无法播放"
            playButton.isEnabled = false
        }
    }

    private fun toggle() {
        val p = player ?: return
        if (!prepared) return
        if (p.isPlaying) {
            p.pause()
            playButton.setIconResource(R.drawable.ic_play)
        } else {
            p.start()
            playButton.setIconResource(R.drawable.ic_pause)
        }
    }

    private fun updateProgress() {
        val p = player ?: return
        if (!prepared) return
        if (p.isPlaying) {
            seekBar.progress = p.currentPosition
            current.text = Formatters.duration(p.currentPosition.toLong())
        }
    }

    override fun onDetachedFromWindow() {
        handler.removeCallbacksAndMessages(null)
        runCatching { player?.stop() }
        runCatching { player?.release() }
        player = null
        super.onDetachedFromWindow()
    }
}
