package com.example.voicestudio

import android.Manifest
import android.content.Intent
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.speech.tts.TextToSpeech
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import java.io.File
import java.util.Locale

class MainActivity : ComponentActivity(), TextToSpeech.OnInitListener {
    private var tts: TextToSpeech? = null
    private var recorder: MediaRecorder? = null
    private var recordingFile: File? = null
    private var player: MediaPlayer? = null
    private var ttsReady = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        tts = TextToSpeech(this, this)
        setContent { VoiceStudioScreen() }
    }

    override fun onInit(status: Int) {
        ttsReady = status == TextToSpeech.SUCCESS
        if (ttsReady) tts?.language = Locale.getDefault()
    }

    private fun startRecording(): File {
        val file = File(cacheDir, "voice_sample_${System.currentTimeMillis()}.m4a")
        val r = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(this) else @Suppress("DEPRECATION") MediaRecorder()
        r.setAudioSource(MediaRecorder.AudioSource.MIC)
        r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
        r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
        r.setOutputFile(file.absolutePath)
        r.prepare()
        r.start()
        recorder = r
        recordingFile = file
        return file
    }

    private fun stopRecording() {
        try { recorder?.stop() } catch (_: Exception) {}
        recorder?.release()
        recorder = null
    }

    private fun speak(text: String) {
        if (ttsReady && text.isNotBlank()) {
            tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "voice-studio-utterance")
        }
    }

    private fun play(uri: Uri) {
        try {
            player?.release()
            player = MediaPlayer().apply {
                setDataSource(this@MainActivity, uri)
                setOnPreparedListener { it.start() }
                prepareAsync()
            }
        } catch (_: Exception) {}
    }

    @Composable
    private fun VoiceStudioScreen() {
        var selectedAudio by remember { mutableStateOf<Uri?>(null) }
        var audioLabel by remember { mutableStateOf("Аудиофайл не выбран") }
        var text by remember { mutableStateOf("") }
        var consent by remember { mutableStateOf(false) }
        var isRecording by remember { mutableStateOf(false) }
        var status by remember { mutableStateOf("Готово к работе") }

        val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
            if (uri != null) {
                selectedAudio = uri
                audioLabel = uri.lastPathSegment ?: "Выбран аудиофайл"
                status = "Файл добавлен. Можно прослушать."
            }
        }
        val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) {
                try {
                    startRecording()
                    isRecording = true
                    status = "Идёт запись. Нажмите «Остановить» по завершении."
                } catch (e: Exception) { status = "Не удалось начать запись: ${e.message}" }
            } else status = "Для записи требуется разрешение на микрофон."
        }

        MaterialTheme(colorScheme = lightColorScheme()) {
            Scaffold { padding ->
                Column(
                    Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Text("Voice Studio", style = MaterialTheme.typography.headlineLarge)
                    Text("Голосовые инструменты", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Card {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text("1. Добавить образец голоса", style = MaterialTheme.typography.titleMedium)
                            Text("Используйте только собственную запись или аудио человека, который явно разрешил такое использование.")
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = { picker.launch("audio/*") }, modifier = Modifier.weight(1f)) {
                                    Icon(Icons.Default.UploadFile, null); Spacer(Modifier.width(6.dp)); Text("Загрузить MP3")
                                }
                                OutlinedButton(onClick = { if (!isRecording) permission.launch(Manifest.permission.RECORD_AUDIO) else {
                                    stopRecording(); isRecording = false
                                    status = "Запись сохранена во временный файл."
                                    audioLabel = recordingFile?.name ?: "Запись готова"
                                } }, modifier = Modifier.weight(1f)) {
                                    Icon(Icons.Default.Mic, null); Spacer(Modifier.width(6.dp)); Text(if (isRecording) "Остановить" else "Записать")
                                }
                            }
                            Text(audioLabel, style = MaterialTheme.typography.bodySmall)
                            Row {
                                Checkbox(checked = consent, onCheckedChange = { consent = it })
                                Text("У меня есть разрешение владельца голоса", modifier = Modifier.padding(top = 12.dp))
                            }
                            Button(
                                onClick = { selectedAudio?.let { play(it); status = "Воспроизведение исходного аудио." } },
                                enabled = selectedAudio != null,
                                modifier = Modifier.fillMaxWidth()
                            ) { Icon(Icons.Default.PlayArrow, null); Text("Прослушать загруженный файл") }
                        }
                    }
                    Card {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text("2. Озвучить текст", style = MaterialTheme.typography.titleMedium)
                            OutlinedTextField(
                                value = text, onValueChange = { text = it },
                                label = { Text("Введите текст") },
                                modifier = Modifier.fillMaxWidth(), minLines = 3
                            )
                            Button(
                                onClick = { speak(text); status = "Текст озвучивается системным голосом Android." },
                                enabled = text.isNotBlank(),
                                modifier = Modifier.fillMaxWidth()
                            ) { Text("Прослушать текст") }
                            Text("В этой стартовой версии используется системный голос Android. Загрузка образца пока не клонирует голос.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Card {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("3. Изменение голоса в реальном времени", style = MaterialTheme.typography.titleMedium)
                            Text("Раздел подготовлен как точка расширения. Для безопасного live voice-conversion потребуется отдельный аудиодвижок; он не включён в эту демонстрационную сборку.")
                            OutlinedButton(onClick = { status = "Live-эффекты появятся после подключения аудиодвижка." }, modifier = Modifier.fillMaxWidth()) {
                                Text("Открыть настройки эффектов")
                            }
                        }
                    }
                    Text(status, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
                    Text("Важно: не выдавайте синтезированную речь за настоящую запись человека. При публикации обозначайте её как AI-аудио.", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }

    override fun onDestroy() {
        stopRecording()
        player?.release()
        tts?.stop()
        tts?.shutdown()
        super.onDestroy()
    }
}
