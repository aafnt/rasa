package com.rasa.app.core.common

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.rasa.app.RasaApp
import com.rasa.app.data.AppContainer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch

/** پایه ViewModelها: اجرای امن عملیات و ارسال پیام خطا به کاربر */
abstract class BaseViewModel : ViewModel() {
    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    protected fun say(text: String) { _messages.tryEmit(text) }

    protected fun launchSafe(onDone: (() -> Unit)? = null, block: suspend () -> Unit): Job = viewModelScope.launch {
        try {
            block()
            onDone?.invoke()
        } catch (e: CancellationException) {
            throw e
        } catch (e: IllegalArgumentException) {
            say(e.message ?: "ورودی نامعتبر است")
        } catch (e: Exception) {
            say("خطا: ${e.message ?: "عملیات انجام نشد"}")
        }
    }
}

@Composable
inline fun <reified VM : ViewModel> rasaViewModel(key: String? = null, crossinline build: (AppContainer) -> VM): VM {
    val container = (LocalContext.current.applicationContext as RasaApp).container
    return viewModel(key = key, factory = object : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = build(container) as T
    })
}

@Composable
fun CollectMessages(messages: Flow<String>, show: suspend (String) -> Unit) {
    LaunchedEffect(messages) { messages.collect { show(it) } }
}
