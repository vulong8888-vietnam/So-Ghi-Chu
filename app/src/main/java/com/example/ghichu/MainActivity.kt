package com.example.ghichu

import android.content.ClipData
import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import android.graphics.Color
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ghichu.ui.resolveDark
import androidx.activity.viewModels
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.example.ghichu.ui.NotesApp
import com.example.ghichu.ui.NotesTheme
import kotlinx.coroutines.launch

class MainActivity : FragmentActivity() {
    private val vm: NotesViewModel by viewModels()
    private var authBusy = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val theme by vm.themeIndex.collectAsStateWithLifecycle()
            val mode by vm.themeMode.collectAsStateWithLifecycle()
            val dark = resolveDark(mode)
            // Thanh trạng thái / điều hướng: biểu tượng sáng hay tối cho khớp với giao diện đã chọn.
            LaunchedEffect(dark) {
                val style = if (dark) SystemBarStyle.dark(Color.TRANSPARENT) else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
            }
            NotesTheme(theme, mode) { NotesApp(vm) }
        }
        if (savedInstanceState == null) handle(intent)

        // Trong sổ đã khóa: chặn chụp màn hình và ẩn hình xem trước ở màn hình đa nhiệm.
        lifecycleScope.launch {
            vm.secure.collect { secure ->
                if (secure) window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
                else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
            }
        }
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                vm.authRequest.collect { req ->
                    if (req != null && !authBusy) {
                        authBusy = true
                        Biometrics.authenticate(
                            this@MainActivity, getString(R.string.unlock_title), req.subtitle,
                            onSuccess = { authBusy = false; vm.authRequest.value = null; req.onSuccess() },
                            onCancel = { authBusy = false; vm.authRequest.value = null }
                        )
                    }
                }
            }
        }
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                vm.shareImage.collect { uri ->
                    if (uri != null) {
                        vm.shareImage.value = null
                        val send = Intent(Intent.ACTION_SEND).apply {
                            type = "image/png"
                            putExtra(Intent.EXTRA_STREAM, uri)
                            clipData = ClipData.newRawUri("", uri)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        startActivity(
                            Intent.createChooser(send, getString(R.string.share_page))
                                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handle(intent)
    }

    override fun onStart() { super.onStart(); vm.onAppStarted() }
    override fun onStop() { super.onStop(); vm.onAppStopped() }

    private fun handle(i: Intent?) {
        vm.handleIntent(i?.action, i?.getLongExtra(AppIntents.EXTRA_PAGE_ID, 0) ?: 0)
    }
}
