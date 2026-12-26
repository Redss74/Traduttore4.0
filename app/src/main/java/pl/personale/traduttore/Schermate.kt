package pl.personale.traduttore
import android.app.Activity
import android.app.AlertDialog
import android.app.DownloadManager
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.nl.translate.TranslateRemoteModel
import android.content.ClipboardManager
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.*
import android.text.*
import android.view.Gravity
import android.content.*
import android.provider.Settings
import android.widget.*

const val VIOLA = 0xFF4F46E5.toInt()
fun Context.dp(n: Int) = (n * resources.displayMetrics.density).toInt()
fun Context.scuro() = resources.configuration.uiMode and 48 == 32
fun Context.fondo() = if (scuro()) 0xFF1E1F2B.toInt() else Color.WHITE
fun Context.tenue() = if (scuro()) 0xFF2E3044.toInt() else 0xFFECEBFD.toInt()
fun Context.tondo(colore: Int, raggio: Int = 24) = GradientDrawable().also { it.setColor(colore); it.cornerRadius = dp(raggio).toFloat() }

fun Activity.colonna() = LinearLayout(this).also {
  it.orientation = LinearLayout.VERTICAL; it.setPadding(dp(20), dp(24), dp(20), dp(24))
  setContentView(ScrollView(this).apply { fitsSystemWindows = true; addView(it) })
}
fun LinearLayout.bottone(nome: String, pieno: Boolean = true, az: () -> Unit) = Button(context).also {
  it.text = nome; it.isAllCaps = false; it.textSize = 16f; it.stateListAnimator = null
  it.background = context.tondo(if (pieno) VIOLA else context.tenue())
  it.setTextColor(if (pieno || context.scuro()) Color.WHITE else VIOLA)
  it.setOnClickListener { az() }
  addView(it, LinearLayout.LayoutParams(-1, context.dp(52)).apply { topMargin = context.dp(10) })
}
fun LinearLayout.testo(s: String) = TextView(context).also {
  it.text = s; it.textSize = 17f; it.setPadding(0, context.dp(10), 0, context.dp(4)); addView(it) }

class MainActivity : Activity() {
  private val h = Handler(Looper.getMainLooper())
  private fun scarica(stato: TextView) {
    h.removeCallbacksAndMessages(null)
    val modelli = RemoteModelManager.getInstance()
    val inizio = System.currentTimeMillis()
    var errore: String? = null
    val lavori = listOf("pl", "it").map { l ->
      modelli.download(TranslateRemoteModel.Builder(l).build(), DownloadConditions.Builder().build())
        .addOnFailureListener { errore = "$l: ${it.message}" }
    }
    h.post(object : Runnable {
      override fun run() {
        val sec = (System.currentTimeMillis() - inizio) / 1000
        if (errore != null) stato.text = "Errore $errore"
        else if (lavori.all { it.isSuccessful }) stato.text = "Lingue pronte"
        else {
          var dati = ""
          getSystemService(DownloadManager::class.java).query(DownloadManager.Query())?.use { q ->
            while (q.moveToNext()) {
              fun n(col: String) = q.getLong(q.getColumnIndexOrThrow(col))
              dati += "\nstato ${n(DownloadManager.COLUMN_STATUS)}, motivo ${n(DownloadManager.COLUMN_REASON)}, ${n(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR) / 1024} KB"
            }
          }
          stato.text = "Scarico… $sec s" + dati.ifEmpty { "\nNessun download avviato" }
          if (sec < 300) h.postDelayed(this, 1000) else stato.text = "Tempo scaduto. Fai uno screenshot:$dati"
        }
      }
    })
  }
  override fun onDestroy() { h.removeCallbacksAndMessages(null); super.onDestroy() }
  override fun onCreate(s: Bundle?) {
    super.onCreate(s)
    val c = colonna()
    c.testo("1. Attiva Traduttore nell'accessibilità.\n2. Scarica le lingue (serve Internet).")
    c.bottone("Apri accessibilità") { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
    val stato = c.testo("")
    val log = java.io.File(filesDir, "errore.txt")
    if (log.exists()) {
      val errore = log.readText()
      c.bottone("Copia ultimo errore", false) {
        getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("errore", errore))
      }
      c.testo(errore.take(600))
    }
    c.bottone("Scarica polacco e italiano") { scarica(stato) }
    c.bottone("Cerca nelle Raccolte") { startActivity(Intent(this, CercaActivity::class.java)) }
    c.bottone("Impostazioni AI") { startActivity(Intent(this, ImpostazioniActivity::class.java)) }
    c.bottone("Rispondi in polacco") { startActivity(Intent(this, ReplyActivity::class.java)) }
  }
}

class ReplyActivity : Activity() {
  private lateinit var campo: EditText
  private val h = Handler(Looper.getMainLooper())
  private var polacco = ""
  private var origine = ""

  override fun onCreate(s: Bundle?) {
    super.onCreate(s)
    val radice = FrameLayout(this).apply { fitsSystemWindows = true; setOnClickListener { finish() } }
    val f = LinearLayout(this).apply {
      orientation = LinearLayout.VERTICAL; isClickable = true; setPadding(dp(16), dp(16), dp(16), dp(16))
      background = tondo(fondo(), 28); elevation = dp(12).toFloat()
    }
    radice.addView(ScrollView(this).apply { addView(f) }, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM))
    setContentView(radice)

    val riga = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL; background = tondo(tenue()); setPadding(dp(16), dp(4), dp(4), dp(4)) }
    campo = EditText(this).apply { hint = "Scrivi in italiano…"; background = null; maxLines = 4 }
    riga.addView(campo, LinearLayout.LayoutParams(0, -2, 1f))
    riga.addView(ImageButton(this).apply {
      setImageResource(android.R.drawable.ic_btn_speak_now); contentDescription = "Detta"
      background = tondo(VIOLA); setOnClickListener { detta() }
    }, LinearLayout.LayoutParams(dp(48), dp(48)))
    f.addView(riga)
    val esito = f.testo("")

    val traduzione = Runnable {
      val scritto = campo.text.toString()
      if (scritto.isNotBlank()) traduci(scritto, "it", "pl") { p ->
        if (p == null) esito.text = "Errore di traduzione"
        else traduci(p, "pl", "it") { r ->
          if (scritto == campo.text.toString()) {
            polacco = p; origine = scritto
            esito.text = "PL  $p\n\nIT  ${r ?: "non disponibile"}"
          }
        }
      }
    }
    campo.addTextChangedListener(object : TextWatcher {
      override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
      override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
      override fun afterTextChanged(s: Editable?) {
        h.removeCallbacks(traduzione); esito.text = ""; h.postDelayed(traduzione, 900)
      }
    })

    val toni = LinearLayout(this)
    for (tono in listOf("Cortese", "Formale", "Breve")) toni.bottone(tono, false) {
      if (campo.text.isNotBlank()) Ai.chiedi(this, "Riscrivi il messaggio in italiano in tono $tono, senza cambiarne il senso. Rispondi solo con il messaggio.", campo.text.toString()) { n ->
        AlertDialog.Builder(this).setMessage(n)
          .setPositiveButton("Usa questa") { _, _ -> campo.setText(n) }.setNegativeButton("Tieni la mia", null).show()
      }
    }
    for (i in 0 until toni.childCount) toni.getChildAt(i).layoutParams =
      LinearLayout.LayoutParams(0, dp(48), 1f).apply { marginEnd = dp(6) }
    f.addView(toni)
    f.bottone("Inserisci") {
      if (polacco.isEmpty() || origine != campo.text.toString()) Toast.makeText(this, "Attendi la traduzione", Toast.LENGTH_SHORT).show()
      else {
        getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("pl", polacco))
        finish(); Servizio.attivo?.inserisci(polacco)
      }
    }
    f.bottone("Chiudi", false) { finish() }
  }
  override fun onActivityResult(r: Int, e: Int, d: Intent?) { dettato(d)?.let { campo.setText(it) } }
  override fun onDestroy() { h.removeCallbacksAndMessages(null); super.onDestroy() }
}
