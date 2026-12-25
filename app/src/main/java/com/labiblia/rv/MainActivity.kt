package com.labiblia.rv

import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.OpenableColumns
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.labiblia.rv.databinding.ActivityMainBinding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : AppCompatActivity() {

    private lateinit var b: ActivityMainBinding
    private lateinit var prefs: Prefs

    private val readFragment = ReadFragment()
    private val searchFragment = SearchFragment()
    private val savedFragment = SavedFragment()
    private val plansFragment = PlansFragment()
    private var activeFragment: Fragment = readFragment

    private val jsonPickerLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) handleJsonImport(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        b = ActivityMainBinding.inflate(layoutInflater)
        setContentView(b.root)

        configureFullscreenNoStatusBar()
        applyPaperToneGlobally()

        // Keep bottom nav clear of Android system gesture / navigation bar
        ViewCompat.setOnApplyWindowInsetsListener(b.bottomNav) { view, insets ->
            val navBars = insets.getInsets(WindowInsetsCompat.Type.navigationBars())
            view.setPadding(0, 0, 0, navBars.bottom)
            insets
        }

        if (savedInstanceState == null) {
            supportFragmentManager.beginTransaction()
                .add(R.id.fragmentContainer, plansFragment, "plans").hide(plansFragment)
                .add(R.id.fragmentContainer, savedFragment, "saved").hide(savedFragment)
                .add(R.id.fragmentContainer, searchFragment, "search").hide(searchFragment)
                .add(R.id.fragmentContainer, readFragment, "read")
                .commit()
            activeFragment = readFragment
        }

        b.bottomNav.setOnItemSelectedListener { item ->
            val target = when (item.itemId) {
                R.id.nav_read -> readFragment
                R.id.nav_search -> searchFragment
                R.id.nav_saved -> savedFragment
                R.id.nav_plans -> plansFragment
                else -> readFragment
            }
            if (target !== activeFragment) {
                supportFragmentManager.beginTransaction()
                    .hide(activeFragment)
                    .show(target)
                    .commit()
                activeFragment = target
                hideStatusBar()
            }
            true
        }
    }

    private fun configureFullscreenNoStatusBar() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        @Suppress("DEPRECATION")
        window.addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN)
        hideStatusBar()
    }

    private fun hideStatusBar() {
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.statusBars())
        controller.isAppearanceLightNavigationBars = true
        controller.isAppearanceLightStatusBars = true
    }

    override fun onResume() {
        super.onResume()
        hideStatusBar()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideStatusBar()
    }

    fun applyPaperToneGlobally() {
        val tone = prefs.paperTone
        val bg = ContextCompat.getColor(this, tone.bgRes)
        val nav = ContextCompat.getColor(this, tone.navRes)
        window.decorView.setBackgroundColor(bg)
        window.navigationBarColor = nav
        window.statusBarColor = bg
        b.rootContainer.setBackgroundColor(bg)
        b.bottomNav.setBackgroundColor(nav)

        if (readFragment.isAdded) readFragment.applyPaperTone()
        if (searchFragment.isAdded) searchFragment.applyPaperTone()
        if (savedFragment.isAdded) savedFragment.applyPaperTone()
        if (plansFragment.isAdded) plansFragment.applyPaperTone()
    }

    fun openPassage(bookId: String, chapter: Int, verse: Int?) {
        b.bottomNav.selectedItemId = R.id.nav_read
        readFragment.openPassage(bookId, chapter, verse)
    }

    fun launchBibleJsonPicker() {
        jsonPickerLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
    }

    private fun handleJsonImport(uri: Uri) {
        val displayName = resolveFileName(uri).removeSuffix(".json").ifBlank { "Traducción importada" }
        Toast.makeText(this, "Importando archivo…", Toast.LENGTH_SHORT).show()
        lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) {
                try {
                    val content = contentResolver.openInputStream(uri)
                        ?.bufferedReader(Charsets.UTF_8)
                        ?.use { it.readText() }
                        ?: throw IllegalStateException("No se pudo leer el archivo.")
                    BibleRepository.get(this@MainActivity).importCustomJson(content, displayName)
                } catch (e: Exception) {
                    Result.failure(e)
                }
            }
            result.onSuccess { count ->
                readFragment.reloadAfterBibleChange()
                Toast.makeText(
                    this@MainActivity,
                    "Importación lista: $count versículos ($displayName)",
                    Toast.LENGTH_LONG
                ).show()
            }.onFailure { err ->
                Toast.makeText(
                    this@MainActivity,
                    "No se pudo importar: ${err.message}",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    private fun resolveFileName(uri: Uri): String {
        contentResolver.query(uri, null, null, null, null)?.use { c ->
            val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0 && c.moveToFirst()) return c.getString(idx) ?: ""
        }
        return ""
    }
}
