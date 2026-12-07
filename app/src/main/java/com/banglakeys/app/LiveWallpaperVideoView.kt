package com.banglakeys.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.view.Surface
import android.view.TextureView
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import java.io.File

/**
 * Hardware-accelerated muted looping `.mp4` background layer hosted behind [KeyboardView] inside
 * [KeyboardHostLayout]. Uses zero external video dependencies, shows cached thumbnail artwork
 * while preparing, and automatically pauses whenever hidden, detached, or in password-safe mode.
 */
class LiveWallpaperVideoView(context: Context) : FrameLayout(context) {

    private val posterView = ImageView(context).apply {
        scaleType = ImageView.ScaleType.CENTER_CROP
        layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
        setBackgroundColor(0xFF0C0E16.toInt())
    }

    private val textureView = TextureView(context).apply {
        isOpaque = true
        layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
    }

    private var player: MediaPlayer? = null
    private var surface: Surface? = null
    private var surfaceReady = false
    private var prepared = false
    private var videoWidth = 0
    private var videoHeight = 0

    private var currentVideoPath: String? = null
    private var currentVideoStamp: Long = -1L
    private var backdropActive = false
    private var privacyGuarded = false

    init {
        addView(posterView)
        addView(textureView)
        visibility = View.GONE

        textureView.surfaceTextureListener = object : TextureView.SurfaceTextureListener {
            override fun onSurfaceTextureAvailable(st: SurfaceTexture, w: Int, h: Int) {
                surfaceReady = true
                surface?.release()
                surface = Surface(st)
                if (backdropActive && !privacyGuarded && currentVideoPath != null) {
                    if (player == null) {
                        prepareMediaPlayer(currentVideoPath!!)
                    } else {
                        runCatching { player?.setSurface(surface) }
                        applyCenterCropMatrix()
                        maybeStartPlayback()
                    }
                }
            }

            override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, w: Int, h: Int) {
                applyCenterCropMatrix()
            }

            override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean {
                surfaceReady = false
                runCatching { player?.pause() }
                runCatching { player?.setSurface(null) }
                surface?.release()
                surface = null
                return true
            }

            override fun onSurfaceTextureUpdated(st: SurfaceTexture) = Unit
        }
    }

    fun setVideoSource(file: File?, posterBitmap: Bitmap?) {
        if (file == null || !file.exists() || file.length() < 128L) {
            clearVideo()
            return
        }
        backdropActive = true
        visibility = View.VISIBLE
        if (posterBitmap != null && !posterBitmap.isRecycled) {
            posterView.setImageBitmap(posterBitmap)
        } else {
            posterView.setImageDrawable(null)
            posterView.setBackgroundColor(0xFF0B0D14.toInt())
        }

        val path = file.absolutePath
        val stamp = file.lastModified()
        if (path != currentVideoPath || stamp != currentVideoStamp || player == null) {
            currentVideoPath = path
            currentVideoStamp = stamp
            if (surfaceReady && !privacyGuarded) {
                prepareMediaPlayer(path)
            }
        } else if (!privacyGuarded) {
            maybeStartPlayback()
        }
    }

    fun clearVideo() {
        backdropActive = false
        currentVideoPath = null
        currentVideoStamp = -1L
        releaseMediaPlayer()
        posterView.setImageDrawable(null)
        visibility = View.GONE
    }

    fun setPrivacyMode(privacy: Boolean) {
        if (privacyGuarded == privacy) return
        privacyGuarded = privacy
        if (privacy) {
            runCatching { player?.pause() }
            textureView.visibility = View.INVISIBLE
            posterView.visibility = View.INVISIBLE
        } else if (backdropActive) {
            posterView.visibility = View.VISIBLE
            textureView.visibility = View.VISIBLE
            if (player == null && surfaceReady && currentVideoPath != null) {
                prepareMediaPlayer(currentVideoPath!!)
            } else {
                maybeStartPlayback()
            }
        }
    }

    fun pausePlayback() {
        runCatching {
            if (prepared && player?.isPlaying == true) {
                player?.pause()
            }
        }
    }

    fun resumePlayback() {
        if (!backdropActive || privacyGuarded || currentVideoPath == null) return
        if (player == null && surfaceReady) {
            prepareMediaPlayer(currentVideoPath!!)
        } else {
            maybeStartPlayback()
        }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        applyCenterCropMatrix()
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        if (visibility == View.VISIBLE) {
            resumePlayback()
        } else {
            pausePlayback()
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (backdropActive && !privacyGuarded && visibility == View.VISIBLE) {
            resumePlayback()
        }
    }

    override fun onDetachedFromWindow() {
        releaseMediaPlayer()
        super.onDetachedFromWindow()
    }

    private fun prepareMediaPlayer(path: String) {
        releaseMediaPlayer()
        prepared = false
        val surf = surface ?: return
        runCatching {
            val mp = MediaPlayer()
            player = mp
            mp.setDataSource(path)
            mp.setSurface(surf)
            mp.isLooping = true
            mp.setVolume(0f, 0f)
            mp.setVideoScalingMode(MediaPlayer.VIDEO_SCALING_MODE_SCALE_TO_FIT_WITH_CROPPING)
            mp.setOnVideoSizeChangedListener { _, vw, vh ->
                videoWidth = vw
                videoHeight = vh
                applyCenterCropMatrix()
            }
            mp.setOnPreparedListener {
                prepared = true
                applyCenterCropMatrix()
                maybeStartPlayback()
            }
            mp.setOnErrorListener { _, _, _ ->
                prepared = false
                releaseMediaPlayer()
                true
            }
            mp.prepareAsync()
        }.onFailure {
            prepared = false
            releaseMediaPlayer()
        }
    }

    private fun maybeStartPlayback() {
        val mp = player ?: return
        if (!prepared || !backdropActive || privacyGuarded) return
        if (!isAttachedToWindow || windowVisibility != View.VISIBLE || visibility != View.VISIBLE) return
        runCatching {
            if (!mp.isPlaying) {
                mp.start()
            }
        }
    }

    private fun releaseMediaPlayer() {
        prepared = false
        val mp = player
        player = null
        if (mp != null) {
            runCatching {
                if (mp.isPlaying) mp.stop()
            }
            runCatching { mp.setSurface(null) }
            runCatching { mp.release() }
        }
    }

    private fun applyCenterCropMatrix() {
        val vw = textureView.width.toFloat()
        val vh = textureView.height.toFloat()
        val cw = videoWidth.toFloat()
        val ch = videoHeight.toFloat()
        if (vw <= 0f || vh <= 0f || cw <= 0f || ch <= 0f) return

        val viewRatio = vw / vh
        val videoRatio = cw / ch
        val scaleX: Float
        val scaleY: Float
        if (videoRatio > viewRatio) {
            scaleX = videoRatio / viewRatio
            scaleY = 1f
        } else {
            scaleX = 1f
            scaleY = viewRatio / videoRatio
        }

        val matrix = Matrix()
        matrix.setScale(scaleX, scaleY, vw / 2f, vh / 2f)
        textureView.setTransform(matrix)
    }
}
