package pl.personale.traduttore
import com.google.mlkit.nl.translate.*

fun traduci(testo: String, da: String, a: String, fine: (String?) -> Unit) {
  val t = Translation.getClient(TranslatorOptions.Builder().setSourceLanguage(da).setTargetLanguage(a).build())
  t.downloadModelIfNeeded().continueWithTask { d ->
    if (!d.isSuccessful) throw d.exception!!
    t.translate(testo)
  }.addOnCompleteListener { fine(if (it.isSuccessful) it.result else null); t.close() }
}
