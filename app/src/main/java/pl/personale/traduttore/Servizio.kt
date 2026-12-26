package pl.personale.traduttore
import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.graphics.*
import android.os.*
import android.view.*
import android.view.accessibility.*
import android.widget.*
import com.google.mlkit.nl.languageid.LanguageIdentification
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.*
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlin.math.abs

class Servizio : AccessibilityService() {
  companion object { var attivo: Servizio? = null }
  private val wm by lazy { getSystemService(WindowManager::class.java) }
  private val h = Handler(Looper.getMainLooper())
  private var bottone: View? = null
  private var sopra: View? = null

  private fun params(w: Int, hh: Int) = WindowManager.LayoutParams(w, hh,
    WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
      WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS, PixelFormat.TRANSLUCENT).apply {
    gravity = Gravity.TOP or Gravity.START
    layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
  }

  override fun onServiceConnected() {
    attivo = this
    val b = TextView(this).apply {
      text = "A文"; textSize = 18f; gravity = Gravity.CENTER
      setTextColor(Color.WHITE); background = tondo(VIOLA, 30); elevation = dp(6).toFloat()
    }
    val lato = dp(60)
    val p = params(lato, lato).apply { y = 400 }
    var x0 = 0f; var y0 = 0f; var px = 0; var py = 0; var mosso = false; var lungo = false
    val pressione = Runnable { lungo = true; menu() }
    b.setOnTouchListener { _, e ->
      when (e.action) {
        MotionEvent.ACTION_DOWN -> { x0 = e.rawX; y0 = e.rawY; px = p.x; py = p.y; mosso = false; lungo = false; h.postDelayed(pressione, 500) }
        MotionEvent.ACTION_MOVE -> if (abs(e.rawX - x0) + abs(e.rawY - y0) > 25) {
          mosso = true; h.removeCallbacks(pressione)
          p.x = px + (e.rawX - x0).toInt(); p.y = py + (e.rawY - y0).toInt(); wm.updateViewLayout(b, p)
        }
        MotionEvent.ACTION_UP -> { h.removeCallbacks(pressione); if (!mosso && !lungo) cattura() }
        MotionEvent.ACTION_CANCEL -> h.removeCallbacks(pressione)
      }
      true
    }
    wm.addView(b, p); bottone = b
  }

  private fun chiudi() { sopra?.let { wm.removeView(it) }; sopra = null }
  private fun avviso(s: String) = Toast.makeText(this, s, Toast.LENGTH_LONG).show()

  private fun menu() {
    chiudi()
    val l = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; background = tondo(fondo(), 28); setPadding(dp(16), dp(8), dp(16), dp(18)) }
    fun voce(nome: String, az: () -> Unit) { l.bottone(nome, false) { chiudi(); az() } }
    if (Bozza.attiva) {
      voce("Fine raccolta") { Bozza.attiva = false; tasto("A文"); apri(RaccoltaActivity::class.java) }
      voce("Annulla raccolta") { Bozza.foto.forEach { java.io.File(filesDir, it).delete() }; Bozza.azzera(); tasto("A文") }
    } else voce("Raccogli") { Bozza.azzera(); Bozza.attiva = true; tasto("+"); avviso("Tocca + a ogni schermata, poi tieni premuto per finire") }
    voce("Rispondi") { apri(ReplyActivity::class.java) }
    voce("Apri app") { apri(MainActivity::class.java) }
    voce("Chiudi") {}
    wm.addView(l, params(-1, -2).apply { gravity = Gravity.BOTTOM; flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE }); sopra = l
  }
  private fun apri(c: Class<*>) = startActivity(Intent(this, c).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))

  private fun cattura() {
    chiudi(); bottone?.visibility = View.INVISIBLE
    h.postDelayed({
      takeScreenshot(Display.DEFAULT_DISPLAY, mainExecutor, object : TakeScreenshotCallback {
        override fun onSuccess(r: ScreenshotResult) {
          bottone?.visibility = View.VISIBLE
          val bmp = Bitmap.wrapHardwareBuffer(r.hardwareBuffer, r.colorSpace)?.copy(Bitmap.Config.ARGB_8888, false)
          r.hardwareBuffer.close()
          if (bmp != null) { if (Bozza.attiva) aggiungi(bmp) else leggi(bmp) }
        }
        override fun onFailure(c: Int) { bottone?.visibility = View.VISIBLE; avviso("Cattura non riuscita ($c), riprova") }
      })
    }, 200)
  }

  private fun tasto(s: String) { (bottone as? TextView)?.text = s }
  private fun aggiungi(bmp: Bitmap) {
    TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS).process(InputImage.fromBitmap(bmp, 0))
      .addOnSuccessListener { t ->
        val nome = "s${System.currentTimeMillis()}.jpg"
        openFileOutput(nome, MODE_PRIVATE).use { bmp.compress(Bitmap.CompressFormat.JPEG, 70, it) }
        Bozza.foto.add(nome)
        t.textBlocks.flatMap { it.lines }.forEach { Bozza.righe.add(it.text.trim()) }
        avviso("Schermata ${Bozza.foto.size} aggiunta")
      }.addOnFailureListener { avviso("Lettura non riuscita, riprova") }
  }
  private fun leggi(bmp: Bitmap) {
    TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS).process(InputImage.fromBitmap(bmp, 0))
      .addOnSuccessListener { mostra(it.textBlocks) }
      .addOnFailureListener { avviso("Non riesco a leggere il testo") }
  }

  private fun mostra(blocchi: List<Text.TextBlock>) {
    if (blocchi.isEmpty()) { avviso("Nessun testo trovato"); return }
    val f = FrameLayout(this).apply { setOnClickListener { chiudi() } }
    wm.addView(f, params(-1, -1)); sopra = f
    val barra = LinearLayout(this)
    barra.bottone("Rispondi") { chiudi(); apri(ReplyActivity::class.java) }
    f.addView(barra, FrameLayout.LayoutParams(dp(160), -2, Gravity.BOTTOM or Gravity.START).apply { leftMargin = dp(16); bottomMargin = dp(48) })
    avviso("Traduco… tocca lo schermo per chiudere")
    val lingue = LanguageIdentification.getClient()
    var restanti = blocchi.size
    var fatti = 0
    var errori = 0
    fun contato() { if (--restanti == 0) avviso(if (errori > 0) "Traduzione non riuscita: apri l'app e scarica le lingue" else if (fatti == 0) "Nessun testo straniero trovato" else "Tradotti $fatti testi") }
    for (b in blocchi) {
      val r = b.boundingBox
      if (r == null) { contato(); continue }
      lingue.identifyLanguage(b.text).addOnSuccessListener { l ->
        if (l == "it") { contato(); return@addOnSuccessListener }
        val da = if (l in listOf("en", "de", "fr", "es")) l else "pl"
        traduci(b.text.replace('\n', ' '), da, "it") { t ->
          if (t == null) errori++ else fatti++
          if (t != null) f.addView(TextView(this).apply {
            text = t; setTextColor(Color.BLACK); setBackgroundColor(0xF5FFF9C4.toInt())
            minHeight = r.height()
            textSize = 13f
          }, FrameLayout.LayoutParams(r.width(), -2).apply { leftMargin = r.left; topMargin = r.top }); barra.bringToFront()
          contato()
        }
      }
    }
  }

  fun inserisci(testo: String) {
    h.postDelayed({
      val n = rootInActiveWindow?.let { it.findFocus(AccessibilityNodeInfo.FOCUS_INPUT) ?: campo(it) }
      val a = Bundle().apply { putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, testo) }
      val ok = n != null && n.isEditable && !n.isPassword && n.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, a)
      avviso(if (ok) "Inserito. Controlla e invia tu." else "Testo copiato: incollalo nel campo")
    }, 800)
  }
  private fun campo(n: AccessibilityNodeInfo): AccessibilityNodeInfo? {
    if (n.isEditable) return n
    for (i in 0 until n.childCount) n.getChild(i)?.let { c -> campo(c)?.let { return it } }
    return null
  }

  override fun onAccessibilityEvent(e: AccessibilityEvent?) {}
  override fun onInterrupt() {}
  override fun onUnbind(i: Intent?): Boolean { chiudi(); bottone?.let { wm.removeView(it) }; attivo = null; return false }
}
