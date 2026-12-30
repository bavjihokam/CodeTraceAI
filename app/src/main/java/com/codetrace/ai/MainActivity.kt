package com.codetrace.ai

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.codetrace.ai.ui.CodeTraceApp
import com.codetrace.ai.ui.CodeTraceViewModel
import com.codetrace.ai.ui.theme.CodeTraceTheme

class MainActivity : ComponentActivity() {

    private lateinit var viewModel: CodeTraceViewModel

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        viewModel = CodeTraceViewModel(applicationContext)

        setContent {
            CodeTraceTheme {
                CodeTraceApp(viewModel = viewModel)
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        if (::viewModel.isInitialized) {
            viewModel.release()
        }
    }
}
