package cz.spanelskaslovicka.app

import android.app.Activity
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.*
import android.view.Gravity
import android.view.View
import android.widget.*
import android.widget.LinearLayout.LayoutParams
import kotlin.math.roundToInt

internal class CeramicHome(
    private val host: Activity, private val root: LinearLayout, night: Boolean, name: String
) {
    private val config = host.resources.configuration
    private val compact = config.screenWidthDp < 360 || config.fontScale > 1.15f
    private fun dp(n: Int) = (n * host.resources.displayMetrics.density).roundToInt()
    private fun color(hex: String) = Color.parseColor("#$hex")
    private val ink = color(if (night) "DBE9FF" else "163869")
    private val paper = color(if (night) "101B2B" else "FFFBEF")
    private val surface = color(if (night) "192D46" else "FFFFFF")
    private val selected = color(if (night) "254873" else "E4EDF9")
    private val edge = color(if (night) "627FA1" else "B1C2D6")
    private val gold = color("C39647")
    private val blue = color("133E79")
    private val cream = color("FFFBEF")
    private val serif = Typeface.createFromAsset(host.assets, "design/fraunces.ttf")
    private val body = column()
    private fun column() = LinearLayout(host).apply { orientation = LinearLayout.VERTICAL }
    private fun full(top: Int = 0) = LayoutParams(-1,-2).apply { topMargin = dp(top) }
    private fun share(weight: Float = 1f) = LayoutParams(0,-2,weight)
    private fun box(fill: Int, radius: Int, border: Int = 0) = GradientDrawable().apply {
        setColor(fill)
        cornerRadius = dp(radius).toFloat()
        if (border != 0) setStroke(dp(1),border)
    }
    private fun icon(id: Int, tint: Int) = host.getDrawable(id)!!.mutate().apply { setTint(tint) }
    private fun title(value: String, size: Float, symbol: Int = 0) = TextView(host).apply {
        text = value
        typeface = serif
        textSize = size
        setTextColor(ink)
        gravity = Gravity.CENTER
        if (symbol != 0) {
            gravity = Gravity.CENTER_VERTICAL
            compoundDrawablePadding = dp(8)
            setCompoundDrawablesRelativeWithIntrinsicBounds(icon(symbol,ink),null,null,null)
        }
    }
    private fun rule() = View(host).apply { setBackgroundColor(gold) }

    init {
        host.window.statusBarColor = blue
        (root.parent as View).setBackgroundColor(paper)
        root.setPadding(0,0,0,dp(22))
        val strip = LinearLayout(host)
        repeat((config.screenWidthDp / 48f).roundToInt().coerceAtLeast(1)) {
            strip.addView(ImageView(host).apply {
                setImageResource(R.drawable.azulejo)
                scaleType = ImageView.ScaleType.CENTER_CROP
            }, LayoutParams(0,-1,1f))
        }
        root.addView(strip,LayoutParams(-1,dp(46)))
        root.addView(rule(),LayoutParams(-1,dp(1)))
        val side = maxOf(dp(if (compact) 14 else 22), (dp(config.screenWidthDp)-dp(580))/2)
        body.setPadding(side,0,side,0)
        root.addView(body,full())
        body.addView(title("Slovníček",if (compact) 35f else 43f),full(10))
        val flourish = LinearLayout(host).apply { gravity = Gravity.CENTER }
        flourish.addView(rule(),LayoutParams(dp(54),dp(1)))
        flourish.addView(title("  ✤  ",15f).apply {
            setTextColor(gold)
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        })
        flourish.addView(rule(),LayoutParams(dp(54),dp(1)))
        body.addView(flourish,full())
        body.addView(title("¡Hola, $name!",24f),full())
    }

    private fun action(label: String, symbol: Int, fill: Int, tint: Int, size: Float, click: () -> Unit) =
        Button(host).apply {
            text = label
            isAllCaps = false
            typeface = if (size >= 18f) serif else Typeface.DEFAULT_BOLD
            textSize = size
            minWidth = 0
            minHeight = dp(50)
            setPadding(dp(10),dp(6),dp(10),dp(6))
            backgroundTintList = null
            stateListAnimator = null
            elevation = 0f
            background = RippleDrawable(ColorStateList.valueOf(0x447897BC),box(fill,12),box(Color.WHITE,12))
            setTextColor(tint)
            setCompoundDrawablesRelativeWithIntrinsicBounds(icon(symbol,tint),null,null,null)
            compoundDrawablePadding = dp(4)
            setOnClickListener { if (root.isAttachedToWindow) click() }
        }

    fun picker(label: String, click: () -> Unit) {
        body.addView(action(label,R.drawable.ceramic_book_open,selected,ink,16f,click), full(8))
    }

    fun resume(test: ActiveTest, click: () -> Unit) {
        val card = column().apply {
            background = box(blue,19)
            setPadding(dp(16),dp(10),dp(16),dp(16))
        }
        val row = LinearLayout(host).apply { gravity = Gravity.CENTER_VERTICAL }
        val info = column()
        val kind = if (test.practice) "Procvičení" else "Test"
        info.addView(title("$kind · ${test.position} z ${test.ids.size} hotovo",16f).apply {
            gravity = Gravity.START
            setTextColor(cream)
        })
        info.addView(ProgressBar(host,null,android.R.attr.progressBarStyleHorizontal).apply {
            max = test.ids.size
            progress = test.position
            progressTintList = ColorStateList.valueOf(color("FFCF6A"))
            progressBackgroundTintList = ColorStateList.valueOf(color("5277A5"))
        },full(4))
        row.addView(info,share())
        row.addView(ImageView(host).apply {
            setImageResource(R.drawable.azulejo)
            scaleType = ImageView.ScaleType.CENTER_CROP
            background = box(blue,30)
            clipToOutline = true
            alpha = .78f
        },LayoutParams(dp(54),dp(54)).apply { marginStart = dp(12) })
        card.addView(row,full())
        val label = if (test.position < test.ids.size) "Pokračovat v testu" else "Zobrazit výsledky"
        card.addView(action(label,R.drawable.ceramic_play,cream,blue,18f,click),full(10))
        body.addView(card,full(14))
    }

    private fun states(on: Drawable, off: Drawable) = StateListDrawable().apply {
        addState(intArrayOf(android.R.attr.state_checked),on)
        addState(intArrayOf(),off)
    }

    fun select(label: String, symbol: Int, paired: Boolean, options: List<Pair<String,String>>,
               current: String, changed: (String) -> Unit) {
        body.addView(title(label,18f,symbol),full(16))
        val horizontal = paired && !compact
        val group = RadioGroup(host).apply {
            orientation = if (horizontal) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL
            if (!paired) background = box(surface,12,edge)
        }
        for ((key,value) in options) {
            if (!paired && group.childCount > 0) {
                group.addView(View(host).apply { setBackgroundColor(edge) },
                    RadioGroup.LayoutParams(-1,dp(1)).apply { setMargins(dp(12),0,dp(12),0) })
            }
            val radio = RadioButton(host).apply {
                id = View.generateViewId()
                text = value
                tag = key
                textSize = 15f
                setTextColor(ink)
                minHeight = dp(50)
                setPadding(dp(12),dp(6),dp(8),dp(6))
                buttonDrawable = null
                val check = LayerDrawable(arrayOf(box(ink,12),icon(R.drawable.ceramic_check,paper)))
                check.setLayerInset(1,dp(2),dp(2),dp(2),dp(2))
                val marker = states(check,box(Color.TRANSPARENT,12,edge))
                marker.setBounds(0,0,dp(20),dp(20))
                setCompoundDrawablesRelative(marker,null,null,null)
                compoundDrawablePadding = dp(8)
                background = RippleDrawable(ColorStateList.valueOf(0x337897BC),
                    if (paired) states(box(selected,11,ink),box(surface,11,edge)) else null,
                    box(Color.WHITE,11))
            }
            val params = if (horizontal) RadioGroup.LayoutParams(0,-2,1f) else RadioGroup.LayoutParams(-1,-2)
            if (paired && group.childCount > 0) {
                if (horizontal) params.marginStart = dp(8) else params.topMargin = dp(6)
            }
            group.addView(radio,params)
            if (key == current) group.check(radio.id)
        }
        group.setOnCheckedChangeListener { g,id -> changed(g.findViewById<RadioButton>(id).tag as String) }
        body.addView(group,full(7))
    }

    fun actions(active: Boolean, begin: (Boolean) -> Unit, dictionary: () -> Unit, settings: () -> Unit) {
        val start = if (active) "Nový test" else "Zahájit test · 20 slovíček"
        body.addView(action(start,R.drawable.ceramic_circle_plus,blue,cream,18f) { begin(false) },full(18))
        body.addView(action("Procvičit známá slovíčka",R.drawable.ceramic_repeat_2,0,ink,16f) { begin(true) },full(3))
        val nav = LinearLayout(host).apply {
            orientation = if (compact) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        nav.addView(action("Slovník",R.drawable.ceramic_book_open,0,ink,15f,dictionary),
            if (compact) full() else share(2f))
        if (!compact) nav.addView(rule(),LayoutParams(dp(1),dp(24)))
        nav.addView(action("Nastavení a výsledky",R.drawable.ceramic_settings,0,ink,15f,settings),
            if (compact) full() else share(3.5f))
        body.addView(rule(),LayoutParams(-1,dp(1)).apply { topMargin = dp(8) })
        body.addView(nav,full())
        body.addView(rule(),LayoutParams(-1,dp(1)))
    }
}
