package com.onlycam.remote

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlertDialog
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/** The screen. The Bluetooth remote and the phone list are in [Remote]. */
class MainActivity : Activity(), Remote.View {

    private var askedPermission = false

    private val sky = SkyDrawable()
    private lateinit var root: FrameLayout
    private lateinit var status: TextView
    private lateinit var tower: TowerLayout
    private lateinit var ridges: LinearLayout
    private lateinit var problemCard: LinearLayout
    private lateinit var problemText: TextView
    private lateinit var problemAction: TextView
    private lateinit var recordButton: FrameLayout
    private lateinit var eye: EyeView
    private lateinit var ring: RingView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        Remote.load(this)
        setContentView(buildScreen())
        render()
    }

    override fun onResume() {
        super.onResume()
        Remote.view = this
        tryStart()
        render()
    }

    override fun onPause() {
        super.onPause()
        if (Remote.view === this) Remote.view = null
    }

    override fun onDestroy() {
        // A new screen for a setting change keeps the remote. Only a real exit stops it.
        // Android can close an old screen some seconds after the user opens the app again.
        // Then a new screen uses the remote, and it must stay on.
        if (isFinishing && Remote.view == null) Remote.stop()
        super.onDestroy()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<String>, results: IntArray) {
        tryStart()
    }

    // ---- Start checks ----

    @SuppressLint("MissingPermission")
    private fun tryStart() {
        if (Remote.running) return

        val missing = neededPermissions().filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
        if (missing.isNotEmpty()) {
            if (!askedPermission) {
                askedPermission = true
                requestPermissions(missing.toTypedArray(), 1)
            } else {
                showProblem("The Bluetooth permission is not given.", "Open settings") {
                    startActivity(
                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null))
                    )
                }
            }
            return
        }

        val adapter = getSystemService(BluetoothManager::class.java)?.adapter
        if (adapter == null) {
            showProblem("This phone has no Bluetooth.")
            return
        }
        if (!adapter.isEnabled) {
            showProblem("Bluetooth is off.", "Turn on") {
                startActivity(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
            }
            return
        }
        if (adapter.bluetoothLeAdvertiser == null) {
            showProblem("This phone does not support the remote role. Use a different Android phone as the remote.")
            return
        }

        showProblem(null)
        Remote.start(this, adapter.name)
    }

    private fun neededPermissions(): List<String> =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            listOf(Manifest.permission.BLUETOOTH_ADVERTISE, Manifest.permission.BLUETOOTH_CONNECT)
        } else {
            emptyList()
        }

    // ---- Remote events ----

    override fun onRemoteChanged() {
        render()
    }

    override fun onRemoteError(message: String) {
        showProblem(message, "Try again") { tryStart() }
        render()
    }

    private fun pressAll() {
        if (!Remote.pressAll()) {
            // The remote is off but the ring looks ready. Start the remote and show the true status.
            tryStart()
            render()
            return
        }
        recordButton.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        render()
    }

    // ---- Screen ----

    private fun buildScreen(): View {
        // Header: the app name and one status line.
        val title = titleLine("Lord of the Btns", 40, GOLD).apply { includeFontPadding = false }
        status = carved("", 15f, TEXT).apply {
            includeFontPadding = false
            gravity = Gravity.END
        }
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(8), dp(20), dp(36))
            addView(title, LinearLayout.LayoutParams(MATCH, WRAP))
            addView(status, LinearLayout.LayoutParams(MATCH, WRAP))
        }

        // Problem card: shows a start problem and one button that corrects it.
        problemCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(PROBLEM_CARD)
            setPadding(dp(20), dp(14), dp(20), dp(14))
            visibility = View.GONE
        }
        problemText = text("", 15f, TEXT)
        problemAction = pill("", RED_SOFT)
        problemCard.addView(problemText)
        problemCard.addView(problemAction, LinearLayout.LayoutParams(WRAP, WRAP).apply { topMargin = dp(12) })

        // Record button: gold ring around an eye of fire, on top of the tower.
        eye = EyeView(this)
        ring = RingView(this)
        recordButton = FrameLayout(this).apply {
            setOnClickListener { pressAll() }
            addView(ring, FrameLayout.LayoutParams(MATCH, MATCH))
            addView(eye, FrameLayout.LayoutParams(MATCH, MATCH))
        }
        tower = TowerLayout(this, recordButton).apply { minimumHeight = dp(230) }

        // Camera phones, on one ridge or more.
        ridges = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        val scene = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            // The tower stands behind the first ridge, so it draws below its own view.
            clipChildren = false
            addView(header, LinearLayout.LayoutParams(MATCH, WRAP))
            addView(problemCard, LinearLayout.LayoutParams(MATCH, WRAP).apply { bottomMargin = dp(12) })
            addView(tower, LinearLayout.LayoutParams(MATCH, 0, 1f))
            addView(ridges, LinearLayout.LayoutParams(MATCH, WRAP))
        }
        // The scene fills the screen. It scrolls only when the phones need more space.
        val scroll = ScrollView(this).apply {
            isVerticalScrollBarEnabled = false
            isFillViewport = true
            addView(scene, FrameLayout.LayoutParams(MATCH, WRAP))
        }
        // fitsSystemWindows replaces the padding of its view, so a wrapper takes the system bars.
        return FrameLayout(this).apply {
            fitsSystemWindows = true
            background = sky
            addView(scroll, FrameLayout.LayoutParams(MATCH, MATCH))
            // The sky ends a little below the first ridge line, so no gap shows between the rocks.
            ridges.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> paintSky() }
            scroll.setOnScrollChangeListener { _, _, _, _, _ -> paintSky() }
            root = this
        }
    }

    private fun paintSky() {
        val colors = rocks()
        val scroll = root.getChildAt(0)
        sky.show((scroll.top - scroll.scrollY + ridges.top + groundPx() * 1.1f), Remote.recording, colors.last())
    }

    private fun render() {
        val shown = shownPhones()
        val ready = shown.size
        val canPress = Remote.running && ready > 0
        val recording = Remote.recording

        // The tagline takes the light of the sky. The warning is white, because the user must read it.
        val lost = Remote.phones.all().isNotEmpty() && ready == 0
        status.text = if (lost) "No phone is connected" else "One btn to rule them all"
        status.setTextColor(if (lost) TEXT else if (recording) SKY_ORANGE else SKY_GREEN)

        recordButton.isEnabled = canPress
        recordButton.alpha = if (canPress) 1f else 0.4f
        recordButton.contentDescription = if (recording) "Stop recording" else "Start recording"
        eye.recording = recording
        ring.recording = recording
        tower.recording = recording
        tower.footPx = groundPx() * 1.1f

        ridges.removeAllViews()
        if (shown.isEmpty()) {
            ridges.addView(hint(), LinearLayout.LayoutParams(MATCH, WRAP))
        } else {
            val colors = rocks()
            shown.chunked(columns(ready)).forEachIndexed { line, phones ->
                val behind = if (line == 0) Color.TRANSPARENT else colors[line - 1]
                ridges.addView(ridge(phones, line, behind, colors[line]), LinearLayout.LayoutParams(MATCH, WRAP))
            }
        }
        paintSky()
    }

    /** Only the phones with a connection. The index is the place in the full list, so a phone keeps its title. */
    private fun shownPhones(): List<IndexedValue<Phone>> = Remote.phones.all().withIndex().filter { it.value.connected }

    /** Four phones stand two by two. All other groups stand in lines of three. */
    private fun columns(count: Int) = if (count == 4) 2 else 3

    /** One color for each ridge. The ridge farthest back is the first and has the most light. */
    private fun rocks(): List<Int> {
        val count = shownPhones().size
        val lines = if (count == 0) 1 else (count + columns(count) - 1) / columns(count)
        val far = if (Remote.recording) ROCK_FIRE else ROCK
        return List(lines) { line ->
            val light = 1f - 0.55f * line / lines
            Color.rgb(
                (Color.red(far) * light).toInt(), (Color.green(far) * light).toInt(), (Color.blue(far) * light).toInt(),
            )
        }
    }

    /** The wraiths are smaller when there are many, so all nine fit on one screen. */
    private fun wraithDp() = when (shownPhones().size) {
        0 -> 40
        in 1..3 -> 104
        in 4..6 -> 80
        else -> 56
    }

    /** The ground starts above the hems, so the wraiths stand on it and do not float. */
    private fun groundPx() = dp(SKY_GAP_DP) + dp(wraithDp()) * 0.80f

    private fun hint(): View = RidgeRow(this, 1, false, 0, groundPx(), Color.TRANSPARENT, rocks().first()).apply {
        val lines = if (!Remote.advertising) {
            listOf("The remote is not visible to other phones yet.")
        } else {
            listOf(
                "Add a camera phone",
                "1. Open its bluetooth menu.",
                "2. Pair with \"${Remote.name ?: "this phone"}\".",
                "3. Open its camera in video mode.",
            )
        }
        setPadding(dp(20), groundPx().toInt() + dp(18), dp(20), dp(24))
        val steps = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        for (line in lines) {
            steps.addView(carvedLine(line), LinearLayout.LayoutParams(MATCH, WRAP).apply { bottomMargin = dp(5) })
        }
        addView(steps, LinearLayout.LayoutParams(MATCH, WRAP))
    }

    private fun ridge(phones: List<IndexedValue<Phone>>, line: Int, behind: Int, rock: Int): View {
        val ridge = RidgeRow(this, phones.size, Remote.recording, line, groundPx(), behind, rock)
        ridge.setPadding(dp(6), 0, dp(6), dp(8))
        phones.forEachIndexed { cell, (index, phone) ->
            ridge.addView(rider(phone, index) { ridge.flash(cell) }, LinearLayout.LayoutParams(0, WRAP, 1f))
        }
        return ridge
    }

    /** One camera phone as a ringwraith. Its place in the list gives it its title. */
    private fun rider(phone: Phone, index: Int, flash: () -> Unit): View {
        val title = WRAITHS.getOrElse(index) { "Wraith ${index + 1}" }
        val wraith = WraithView(this, Remote.recording)
        val height = wraithDp()
        val rider = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(4), dp(SKY_GAP_DP), dp(4), dp(6))
            contentDescription = "${phone.name}, $title"
            // A tap sends one press to this phone only, as a test of its connection.
            if (Remote.running) {
                setOnClickListener {
                    it.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                    flash()
                    Remote.press(phone.id)
                }
            }
        }
        rider.addView(wraith, LinearLayout.LayoutParams(dp(height * 5 / 6), dp(height)).apply { bottomMargin = dp(6) })
        // The name of the phone comes first, because it tells which phone to pick up.
        rider.addView(
            carvedLine(phone.name).apply { gravity = Gravity.CENTER },
            LinearLayout.LayoutParams(MATCH, dp(24)),
        )
        rider.addView(
            titleLine(title, 14, GOLD).apply { gravity = Gravity.CENTER },
            LinearLayout.LayoutParams(MATCH, dp(20)),
        )
        // A push to the side removes the phone.
        rider.setOnTouchListener(SwipeToRemove { confirmRemove(phone, title) })
        return rider
    }

    // A removed phone comes back only after a new pair procedure, so ask first.
    private fun confirmRemove(phone: Phone, title: String) {
        AlertDialog.Builder(this)
            .setTitle("Remove $title?")
            .setMessage("${phone.name} gets no more presses. To add it again, forget the remote in the Bluetooth settings of that phone, then pair again.")
            .setPositiveButton("Remove") { _, _ -> Remote.forget(phone.id) }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showProblem(message: String?, action: String? = null, onAction: (() -> Unit)? = null) {
        problemCard.visibility = if (message == null) View.GONE else View.VISIBLE
        problemText.text = message ?: ""
        problemAction.text = action ?: ""
        problemAction.visibility = if (action == null) View.GONE else View.VISIBLE
        problemAction.setOnClickListener { onAction?.invoke() }
    }

    // ---- View helpers ----

    private fun text(value: String, sizeSp: Float, color: Int, bold: Boolean = false): TextView =
        TextView(this).apply {
            text = value
            textSize = sizeSp
            setTextColor(color)
            if (bold) typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        }

    /** One line in the Ringbearer font. The text shrinks when the line is too narrow. */
    private fun titleLine(value: String, maxSp: Int, color: Int): TextView =
        text(value, maxSp.toFloat(), color).apply {
            typeface = resources.getFont(R.font.ringbearer)
            maxLines = 1
            setAutoSizeTextTypeUniformWithConfiguration(8, maxSp, 1, TypedValue.COMPLEX_UNIT_SP)
        }

    /** Text in the Caudex font. The shadow keeps it clear on the fog and the fire. */
    private fun carved(value: String, sizeSp: Float, color: Int): TextView =
        text(value, sizeSp, color).apply {
            typeface = resources.getFont(R.font.caudex_bold)
            setShadowLayer(dp(3).toFloat(), 0f, dp(1).toFloat(), Color.BLACK)
        }

    /** One line of [carved] text. A long line shrinks before it is cut. */
    private fun carvedLine(value: String): TextView =
        carved(value, 16f, TEXT).apply {
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setAutoSizeTextTypeUniformWithConfiguration(11, 16, 1, TypedValue.COMPLEX_UNIT_SP)
        }

    /** Small outlined button. */
    private fun pill(value: String, color: Int): TextView =
        text(value, 14f, color, bold = true).apply {
            background = GradientDrawable().apply {
                cornerRadius = dp(100).toFloat()
                setColor(Color.TRANSPARENT)
                setStroke(dp(1), OUTLINE)
            }
            setPadding(dp(18), dp(9), dp(18), dp(9))
        }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private companion object {
        const val MATCH = LinearLayout.LayoutParams.MATCH_PARENT
        const val WRAP = LinearLayout.LayoutParams.WRAP_CONTENT

        /** Space above the head of a wraith. The flames use it. */
        const val SKY_GAP_DP = 14

        val SKY_GREEN = Color.rgb(0x7F, 0xB5, 0x92)
        val SKY_ORANGE = Color.rgb(0xF0, 0x8A, 0x3C)
        val ROCK = Color.rgb(0x1B, 0x1A, 0x18)
        val ROCK_FIRE = Color.rgb(0x20, 0x0D, 0x09)
        val GOLD = Color.rgb(0xE6, 0xC3, 0x5C)

        /**
         * Titles for the camera phones, in list sequence. There are nine ringwraiths.
         * Tolkien named only Khamul. The last seven names are from the Middle-earth
         * Role Playing game. The font has no letters with accents.
         */
        val WRAITHS = listOf(
            "The Witch-king",
            "Khamul",
            "Dwar of Waw",
            "Indur Dawndeath",
            "Akhorahil the Blind",
            "Hoarmurath of Dir",
            "Adunaphel the Quiet",
            "Ren the Unclean",
            "Uvatha the Horseman",
        )
        val PROBLEM_CARD = Color.rgb(0x2B, 0x15, 0x17)
        val OUTLINE = Color.rgb(0x3A, 0x3A, 0x40)
        val TEXT = Color.rgb(0xF5, 0xF5, 0xF7)
        val RED_SOFT = Color.rgb(0xFF, 0x6B, 0x62)
    }
}
