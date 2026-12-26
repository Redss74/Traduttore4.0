package pl.personale.traduttore
import java.io.File

class App : android.app.Application() {
  override fun onCreate() {
    super.onCreate()
    val prima = Thread.getDefaultUncaughtExceptionHandler()
    Thread.setDefaultUncaughtExceptionHandler { t, e ->
      runCatching { File(filesDir, "errore.txt").writeText(e.stackTraceToString().take(3000)) }
      prima?.uncaughtException(t, e)
    }
  }
}
