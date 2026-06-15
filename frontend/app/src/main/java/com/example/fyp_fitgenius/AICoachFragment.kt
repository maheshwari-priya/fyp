package com.example.fyp_fitgenius

import android.Manifest
import android.app.AlertDialog
import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Base64
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.animation.ScaleAnimation
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import androidx.fragment.app.Fragment
import com.google.android.material.bottomsheet.BottomSheetDialog
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID

class AICoachFragment : Fragment() {

    enum class AttachmentType {
        NONE, DOCUMENT, CAMERA, GALLERY, LOCATION, METRIC, DIET
    }

    private lateinit var chatContainer: LinearLayout
    private lateinit var chatScrollView: ScrollView
    private lateinit var etMessageInput: EditText
    private lateinit var btnSend: ImageButton
    private lateinit var btnMic: FrameLayout
    private lateinit var tvMicAction: TextView
    private lateinit var waveLeft: ImageView
    private lateinit var waveRight: ImageView

    // WhatsApp Attachment Views
    private lateinit var btnAttach: ImageButton
    private lateinit var layoutAttachmentPreview: LinearLayout
    private lateinit var ivPreviewIcon: ImageView
    private lateinit var tvPreviewText: TextView
    private lateinit var btnCancelAttachment: ImageButton

    // Attachment State Variables
    private var selectedAttachmentType = AttachmentType.NONE
    private var attachedFileName = ""
    private var attachedFileSize = ""
    private var attachedCoords = ""
    private var attachedWeight = ""
    private var attachedBodyFat = ""
    private var attachedHeartRate = ""

    private var currentChatState = 0 // 0: Awaiting Name, 1: Awaiting Goal, 2: Free Chat
    private val recordAudioPermissionCode = 1001
    
    private val backendBaseUrl: String
        get() = context?.getSharedPreferences("AppPrefs", Context.MODE_PRIVATE)
            ?.getString("backendUrl", "http://192.168.1.103:8000") ?: "http://192.168.1.103:8000"
            
    private val speechToTextUrl: String
        get() = "$backendBaseUrl/voice/speech-to-text"
        
    private val textCoachUrl: String
        get() = "$backendBaseUrl/voice/text-coach"
        
    private var isRecording = false
    private var mediaRecorder: MediaRecorder? = null
    private var mediaPlayer: MediaPlayer? = null
    private var recordedAudioFile: File? = null
    private val handler = Handler(Looper.getMainLooper())
    private var typingView: View? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        val view = inflater.inflate(R.layout.fragment_ai_coach, container, false)

        // Bind Views
        chatContainer = view.findViewById(R.id.chatContainer)
        chatScrollView = view.findViewById(R.id.chatScrollView)
        etMessageInput = view.findViewById(R.id.etMessageInput)
        btnSend = view.findViewById(R.id.btnSend)
        btnMic = view.findViewById(R.id.btnMic)
        tvMicAction = view.findViewById(R.id.tvMicAction)
        waveLeft = view.findViewById(R.id.waveLeft)
        waveRight = view.findViewById(R.id.waveRight)

        // WhatsApp Attachment Views
        btnAttach = view.findViewById(R.id.btnAttach)
        layoutAttachmentPreview = view.findViewById(R.id.layoutAttachmentPreview)
        ivPreviewIcon = view.findViewById(R.id.ivPreviewIcon)
        tvPreviewText = view.findViewById(R.id.tvPreviewText)
        btnCancelAttachment = view.findViewById(R.id.btnCancelAttachment)

        // Initialize Chat with first message from Agent 1
        addAIMessage("Hi! I'm Agent 1. What's your name?")

        // Send Button Listener
        btnSend.setOnClickListener {
            handleUserSend()
        }

        // Attachment Button Listener (WhatsApp Attachment Trigger)
        btnAttach.setOnClickListener {
            showAttachmentOptions()
        }

        // Cancel Attachment Listener
        btnCancelAttachment.setOnClickListener {
            clearAttachmentSelection()
        }

        // Text input IME options (Send on Keyboard Send)
        etMessageInput.setOnEditorActionListener { _, actionId, event ->
            if (actionId == EditorInfo.IME_ACTION_SEND || 
                (event != null && event.keyCode == KeyEvent.KEYCODE_ENTER && event.action == KeyEvent.ACTION_DOWN)) {
                handleUserSend()
                true
            } else {
                false
            }
        }

        // Voice button listener: tap once to record, tap again to send to AI Coach.
        btnMic.setOnClickListener {
            if (isRecording) {
                stopVoiceRecordingAndSend()
            } else {
                startVoiceRecording()
            }
        }

        return view
    }

    private fun handleUserSend() {
        val userText = etMessageInput.text.toString().trim()

        if (selectedAttachmentType == AttachmentType.NONE && userText.isEmpty()) {
            return
        }

        etMessageInput.setText("")

        if (selectedAttachmentType != AttachmentType.NONE) {
            // Append visual attachment card
            addUserAttachmentMessage(
                selectedAttachmentType,
                attachedFileName,
                attachedFileSize,
                attachedCoords,
                attachedWeight,
                attachedBodyFat,
                attachedHeartRate
            )

            // If text is entered as caption, add it as a separate text message bubble
            if (userText.isNotEmpty()) {
                addUserMessage(userText)
            }

            // Coach handles attachment
            processAIAttachmentResponse(selectedAttachmentType, attachedFileName)

            // Clear preview
            clearAttachmentSelection()
        } else {
            // Standard Text Message
            addUserMessage(userText)
            processAIMessage(userText)
        }
    }

    private fun showAttachmentOptions() {
        val context = context ?: return
        val dialog = BottomSheetDialog(context)
        val dialogView = layoutInflater.inflate(R.layout.dialog_attach_options, null)
        dialog.setContentView(dialogView)

        dialogView.findViewById<View>(R.id.llAttachDocument).setOnClickListener {
            dialog.dismiss()
            selectDocument()
        }
        dialogView.findViewById<View>(R.id.llAttachCamera).setOnClickListener {
            dialog.dismiss()
            selectCamera()
        }
        dialogView.findViewById<View>(R.id.llAttachGallery).setOnClickListener {
            dialog.dismiss()
            selectGallery()
        }
        dialogView.findViewById<View>(R.id.llAttachLocation).setOnClickListener {
            dialog.dismiss()
            selectLocation()
        }
        dialogView.findViewById<View>(R.id.llAttachMetric).setOnClickListener {
            dialog.dismiss()
            selectMetric()
        }
        dialogView.findViewById<View>(R.id.llAttachDiet).setOnClickListener {
            dialog.dismiss()
            selectDiet()
        }

        dialog.show()
    }

    private fun selectDocument() {
        val documents = arrayOf(
            "cardio_assessment_report.pdf",
            "thyroid_blood_panel.pdf",
            "lumbar_spine_xray.pdf",
            "fitgenius_weekly_goals.pdf"
        )
        val builder = AlertDialog.Builder(context)
        builder.setTitle("Select Document")
        builder.setItems(documents) { _, which ->
            selectedAttachmentType = AttachmentType.DOCUMENT
            attachedFileName = documents[which]
            attachedFileSize = when (which) {
                0 -> "1.8 MB"
                1 -> "850 KB"
                2 -> "4.2 MB"
                else -> "210 KB"
            }
            showAttachmentPreview(R.drawable.ic_document, attachedFileName)
        }
        builder.show()
    }

    private fun selectCamera() {
        // Capture mock snapshot
        selectedAttachmentType = AttachmentType.CAMERA
        attachedFileName = "progress_capture_today.jpg"
        attachedFileSize = "2.6 MB"
        showAttachmentPreview(R.drawable.ic_camera, "Captured Progress: $attachedFileName")
        Toast.makeText(context, "Camera Snapshot Selected", Toast.LENGTH_SHORT).show()
    }

    private fun selectGallery() {
        val photos = arrayOf(
            "back_lat_hypertrophy.png",
            "quads_calves_symmetry.png",
            "lean_beef_macro_dinner.png",
            "treadmill_milestone_badge.png"
        )
        val builder = AlertDialog.Builder(context)
        builder.setTitle("Select Gallery Photo")
        builder.setItems(photos) { _, which ->
            selectedAttachmentType = AttachmentType.GALLERY
            attachedFileName = photos[which]
            attachedFileSize = when (which) {
                0 -> "3.1 MB"
                1 -> "2.9 MB"
                2 -> "1.5 MB"
                else -> "920 KB"
            }
            showAttachmentPreview(R.drawable.ic_image, "Gallery: $attachedFileName")
        }
        builder.show()
    }

    private fun selectLocation() {
        val gyms = arrayOf(
            "Gold's Gym Cardio Arena" to "33.6844, 73.0479",
            "FitGenius Premium Athletic Hub" to "33.7294, 73.0931",
            "Oxygen Crossfit Lounge" to "33.6428, 73.0782",
            "Olympic Powerlifting Arena" to "33.7011, 73.0201"
        )
        val gymNames = gyms.map { it.first }.toTypedArray()
        val builder = AlertDialog.Builder(context)
        builder.setTitle("Share Gym / Track Location")
        builder.setItems(gymNames) { _, which ->
            selectedAttachmentType = AttachmentType.LOCATION
            attachedFileName = gyms[which].first
            attachedCoords = gyms[which].second
            showAttachmentPreview(R.drawable.ic_location, "Gym: $attachedFileName")
        }
        builder.show()
    }

    private fun selectMetric() {
        val context = context ?: return
        val builder = AlertDialog.Builder(context)
        builder.setTitle("Attach Body Metrics")

        val layout = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 24, 48, 24)
        }

        val etWeight = EditText(context).apply {
            hint = "Weight (e.g. 74.5 kg)"
            inputType = android.text.InputType.TYPE_CLASS_NUMBER or android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL
        }
        val etBodyFat = EditText(context).apply {
            hint = "Body Fat % (e.g. 14.2)"
            inputType = android.text.InputType.TYPE_CLASS_NUMBER or android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = 16
            }
        }
        val etHR = EditText(context).apply {
            hint = "Heart Rate (e.g. 72 BPM)"
            inputType = android.text.InputType.TYPE_CLASS_NUMBER
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = 16
            }
        }

        layout.addView(etWeight)
        layout.addView(etBodyFat)
        layout.addView(etHR)
        builder.setView(layout)

        builder.setPositiveButton("Attach") { dialog, _ ->
            val w = etWeight.text.toString().trim()
            val bf = etBodyFat.text.toString().trim()
            val hr = etHR.text.toString().trim()

            if (w.isEmpty() || bf.isEmpty() || hr.isEmpty()) {
                Toast.makeText(context, "Please fill in all biometrics!", Toast.LENGTH_SHORT).show()
                return@setPositiveButton
            }

            selectedAttachmentType = AttachmentType.METRIC
            attachedWeight = w
            attachedBodyFat = bf
            attachedHeartRate = hr
            showAttachmentPreview(R.drawable.ic_fitness_stats, "Metrics: $w kg, $bf% BF, $hr BPM")
            dialog.dismiss()
        }
        builder.setNegativeButton("Cancel") { dialog, _ -> dialog.dismiss() }
        builder.show()
    }

    private fun selectDiet() {
        val diets = arrayOf(
            "Lean Bulk Macro Carb-Cycle",
            "Extreme Deficit Shredding Diet",
            "Keto Metabolic Performance",
            "High-Protein Vegetarian Circuit"
        )
        val builder = AlertDialog.Builder(context)
        builder.setTitle("Attach Nutrition Diet Plan")
        builder.setItems(diets) { _, which ->
            selectedAttachmentType = AttachmentType.DIET
            attachedFileName = diets[which]
            showAttachmentPreview(R.drawable.ic_diet, "Diet: $attachedFileName")
        }
        builder.show()
    }

    private fun showAttachmentPreview(iconRes: Int, text: String) {
        layoutAttachmentPreview.visibility = View.VISIBLE
        ivPreviewIcon.setImageResource(iconRes)
        tvPreviewText.text = text
    }

    private fun clearAttachmentSelection() {
        selectedAttachmentType = AttachmentType.NONE
        attachedFileName = ""
        attachedFileSize = ""
        attachedCoords = ""
        attachedWeight = ""
        attachedBodyFat = ""
        attachedHeartRate = ""
        layoutAttachmentPreview.visibility = View.GONE
    }

    private fun addAIMessage(message: String) {
        val messageView = layoutInflater.inflate(R.layout.item_chat_ai, chatContainer, false)
        val tvMessage = messageView.findViewById<TextView>(R.id.tvMessage)
        tvMessage.text = message
        chatContainer.addView(messageView)
        scrollToBottom()
    }

    private fun addUserMessage(message: String) {
        val messageView = layoutInflater.inflate(R.layout.item_chat_user, chatContainer, false)
        val tvMessage = messageView.findViewById<TextView>(R.id.tvMessage)
        tvMessage.text = message
        chatContainer.addView(messageView)
        scrollToBottom()
    }

    private fun addUserAttachmentMessage(
        type: AttachmentType,
        fileName: String,
        fileSize: String,
        coords: String,
        weight: String,
        bodyFat: String,
        heartRate: String
    ) {
        val messageView = layoutInflater.inflate(R.layout.item_chat_user_attachment, chatContainer, false)

        val layoutImage = messageView.findViewById<View>(R.id.layoutImageAttachment)
        val layoutDocument = messageView.findViewById<View>(R.id.layoutDocumentAttachment)
        val layoutLocation = messageView.findViewById<View>(R.id.layoutLocationAttachment)
        val layoutMetric = messageView.findViewById<View>(R.id.layoutMetricAttachment)

        layoutImage.visibility = View.GONE
        layoutDocument.visibility = View.GONE
        layoutLocation.visibility = View.GONE
        layoutMetric.visibility = View.GONE

        when (type) {
            AttachmentType.CAMERA, AttachmentType.GALLERY -> {
                layoutImage.visibility = View.VISIBLE
                val tvCaption = messageView.findViewById<TextView>(R.id.tvImageCaption)
                tvCaption.text = if (type == AttachmentType.CAMERA) "Snapshot: $fileName" else "Gallery: $fileName"
            }
            AttachmentType.DOCUMENT -> {
                layoutDocument.visibility = View.VISIBLE
                val tvName = messageView.findViewById<TextView>(R.id.tvDocumentName)
                val tvSize = messageView.findViewById<TextView>(R.id.tvDocumentSize)
                tvName.text = fileName
                tvSize.text = "$fileSize • PDF"
            }
            AttachmentType.LOCATION -> {
                layoutLocation.visibility = View.VISIBLE
                val tvName = messageView.findViewById<TextView>(R.id.tvLocationName)
                val tvCoords = messageView.findViewById<TextView>(R.id.tvLocationCoords)
                tvName.text = "📍 $fileName"
                tvCoords.text = "Coordinates: $coords"
            }
            AttachmentType.METRIC -> {
                layoutMetric.visibility = View.VISIBLE
                val tvW = messageView.findViewById<TextView>(R.id.tvMetricWeight)
                val tvBF = messageView.findViewById<TextView>(R.id.tvMetricBodyFat)
                val tvHR = messageView.findViewById<TextView>(R.id.tvMetricHeartRate)
                tvW.text = "$weight kg"
                tvBF.text = "$bodyFat %"
                tvHR.text = "$heartRate BPM"
            }
            AttachmentType.DIET -> {
                layoutDocument.visibility = View.VISIBLE
                val tvName = messageView.findViewById<TextView>(R.id.tvDocumentName)
                val tvSize = messageView.findViewById<TextView>(R.id.tvDocumentSize)
                tvName.text = fileName
                tvSize.text = "Diet Plan • Active"
            }
            else -> {}
        }

        chatContainer.addView(messageView)
        scrollToBottom()
    }

    private fun showTypingIndicator() {
        if (typingView != null) return
        typingView = layoutInflater.inflate(R.layout.item_chat_typing, chatContainer, false)
        chatContainer.addView(typingView)
        scrollToBottom()
    }

    private fun hideTypingIndicator() {
        typingView?.let {
            chatContainer.removeView(it)
            typingView = null
        }
    }

    private fun scrollToBottom() {
        chatScrollView.post {
            chatScrollView.fullScroll(View.FOCUS_DOWN)
        }
    }

    private fun processAIMessage(userQuery: String) {
        showTypingIndicator()

        when (currentChatState) {
            0 -> {
                handler.postDelayed({
                    hideTypingIndicator()

                    val name = if (userQuery.contains("name is", ignoreCase = true)) {
                        userQuery.substringAfter("name is").trim()
                    } else if (userQuery.contains("I am", ignoreCase = true)) {
                        userQuery.substringAfter("I am").trim()
                    } else {
                        userQuery
                    }

                    addAIMessage("Great to meet you, $name! Your resting heart rate is 72 BPM.")

                    handler.postDelayed({
                        showTypingIndicator()
                        handler.postDelayed({
                            hideTypingIndicator()
                            addAIMessage("I can help you build customized fitness routines. What is your primary fitness goal today? (e.g. Fat Loss, Muscle Gain, or Endurance)")
                        }, 1200)
                    }, 800)

                    currentChatState = 1
                }, 1500)
            }
            1 -> {
                handler.postDelayed({
                    hideTypingIndicator()

                    val query = userQuery.lowercase()
                    if (query.contains("muscle") || query.contains("gain")) {
                        addAIMessage("Awesome! For muscle hypertrophy, we should focus on a 4-day progressive resistance training split (Upper/Lower or Push/Pull). I'll add hypertrophy tracks to your schedule. 💪")
                    } else if (query.contains("fat") || query.contains("loss") || query.contains("weight")) {
                        addAIMessage("Excellent! For fat loss, our goal is high-intensity interval cardio mixed with steady strength training. Let's aim for a metabolic circuit! 🔥")
                    } else {
                        addAIMessage("Got it! Let's configure your training level next. Are you a Beginner, Intermediate, or an Advanced athlete?")
                    }
                    currentChatState = 2
                }, 1500)
            }
            2 -> {
                // Free chat: call the real AI backend
                sendTextToCoach(userQuery)
            }
        }
    }

    private fun sendTextToCoach(userQuery: String) {
        val cacheDir = context?.cacheDir ?: run {
            hideTypingIndicator()
            return
        }

        Thread {
            try {
                val coachJson = requestCoachResponse(userQuery)
                val aiResponse = coachJson.optString("response").trim()
                val audioBase64 = coachJson.optString("audio_base64")

                handler.post {
                    hideTypingIndicator()
                    if (aiResponse.isNotEmpty()) {
                        addAIMessage(aiResponse)
                    } else {
                        addAIMessage("I'm sorry, I couldn't process that. Please try again.")
                    }

                    // Play audio response if available
                    if (audioBase64.isNotEmpty()) {
                        try {
                            val audioBytes = Base64.decode(audioBase64, Base64.DEFAULT)
                            val responseAudioFile = File(cacheDir, "fitgenius_text_coach_${System.currentTimeMillis()}.mp3")
                            responseAudioFile.writeBytes(audioBytes)
                            playAudioResponse(responseAudioFile)
                        } catch (e: Exception) {
                            // Audio playback is optional; text response is already shown
                        }
                    }
                }
            } catch (error: Exception) {
                handler.post {
                    hideTypingIndicator()
                    addAIMessage("I couldn't reach the AI coach right now. Please make sure the FitGenius backend is running, then try again.")
                    Toast.makeText(context, error.message ?: "AI Coach request failed", Toast.LENGTH_LONG).show()
                }
            }
        }.start()
    }

    private fun processAIAttachmentResponse(type: AttachmentType, name: String) {
        showTypingIndicator()

        handler.postDelayed({
            hideTypingIndicator()

            val coachFeedback = when (type) {
                AttachmentType.CAMERA, AttachmentType.GALLERY -> {
                    "Awesome progress photo attached! I've scanned the alignment of your chest and shoulders. Your muscular symmetry looks spectacular. Based on your definition, I recommend shifting your split to include 3 sets of Incline Dumbbell Presses to target the upper clavicular head. Let's keep making gains! 💪"
                }
                AttachmentType.DOCUMENT -> {
                    "I've parsed the medical fitness report: `$name`. Your metabolic parameters and thyroid activity are excellent! To optimize performance during your hypertrophic split, let's maintain a solid 2.2g of protein per kg of bodyweight. Let me know if you need a customized grocery list!"
                }
                AttachmentType.LOCATION -> {
                    "Logged your check-in at `$name`! That's a state-of-the-art facility. Make sure to take advantage of their cable machines today. I suggest starting with a 10-minute dynamic warm-up on the rowing machine, followed by a heavy compound lift. Push hard! 🏋️‍♂️"
                }
                AttachmentType.METRIC -> {
                    "Biometrics updated successfully! Weight: $attachedWeight kg, Body Fat: $attachedBodyFat%, Heart Rate: $attachedHeartRate BPM. At your current body fat, you have an athletic composition! I have calculated your new TDEE (Total Daily Energy Expenditure) to be around 2,750 kcal. Let's calibrate your daily caloric target to achieve peak metabolic output!"
                }
                AttachmentType.DIET -> {
                    "Fabulous choice! The nutrition plan `$name` has been successfully linked to your FitGenius profile. This meal plan features high protein and slow-digesting complex carbs to keep your glycogen stores full for intense sessions. Remember to drink at least 3.5 liters of water daily!"
                }
                else -> {
                    "Attachment received! I'm analyzing the data to customize your workout dashboard. Keep up the high energy!"
                }
            }

            addAIMessage(coachFeedback)
            currentChatState = 2
        }, 1500)
    }

    private fun startVoiceRecording() {
        val context = context ?: return
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), recordAudioPermissionCode)
            return
        }

        val audioFile = File(context.cacheDir, "fitgenius_voice_${System.currentTimeMillis()}.m4a")

        try {
            mediaRecorder = createMediaRecorder(context).apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioSamplingRate(44100)
                setAudioEncodingBitRate(128000)
                setOutputFile(audioFile.absolutePath)
                prepare()
                start()
            }
            recordedAudioFile = audioFile
            isRecording = true
            setRecordingUi(true)
            Toast.makeText(context, "Recording voice...", Toast.LENGTH_SHORT).show()
        } catch (error: Exception) {
            mediaRecorder?.release()
            mediaRecorder = null
            recordedAudioFile = null
            isRecording = false
            setRecordingUi(false)
            Toast.makeText(context, "Could not start microphone: ${error.message}", Toast.LENGTH_LONG).show()
        }
    }

    private fun stopVoiceRecordingAndSend() {
        val audioFile = recordedAudioFile

        try {
            mediaRecorder?.stop()
        } catch (error: RuntimeException) {
            Toast.makeText(context, "Recording was too short. Try again.", Toast.LENGTH_SHORT).show()
        } finally {
            mediaRecorder?.release()
            mediaRecorder = null
            isRecording = false
            setRecordingUi(false)
        }

        if (audioFile == null || !audioFile.exists() || audioFile.length() == 0L) {
            return
        }

        sendVoiceToCoach(audioFile)
    }

    @Suppress("DEPRECATION")
    private fun createMediaRecorder(context: Context): MediaRecorder {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(context)
        } else {
            MediaRecorder()
        }
    }

    private fun sendVoiceToCoach(audioFile: File) {
        val cacheDir = context?.cacheDir ?: return
        setProcessingUi(true)
        showTypingIndicator()

        Thread {
            try {
                val transcription = requestTranscription(audioFile).trim()
                if (transcription.isEmpty()) {
                    throw IOException("Whisper did not return any transcribed text.")
                }

                saveVoiceTranscription(transcription)

                handler.post {
                    hideTypingIndicator()
                    addUserMessage(transcription)
                    showTypingIndicator()
                }

                val coachJson = requestCoachResponse(transcription)
                val aiResponse = coachJson.optString("response").trim()
                val audioBase64 = coachJson.optString("audio_base64")
                val audioBytes = Base64.decode(audioBase64, Base64.DEFAULT)
                val responseAudioFile = File(cacheDir, "fitgenius_coach_response_${System.currentTimeMillis()}.mp3")
                responseAudioFile.writeBytes(audioBytes)

                handler.post {
                    hideTypingIndicator()
                    setProcessingUi(false)
                    if (aiResponse.isNotEmpty()) {
                        addAIMessage(aiResponse)
                    }
                    playAudioResponse(responseAudioFile)
                    currentChatState = 2
                }
            } catch (error: Exception) {
                handler.post {
                    hideTypingIndicator()
                    setProcessingUi(false)
                    addAIMessage("I couldn't process the voice message. Please make sure the FitGenius backend is running, then try again.")
                    Toast.makeText(context, error.message ?: "AI Coach request failed", Toast.LENGTH_LONG).show()
                }
            } finally {
                audioFile.delete()
            }
        }.start()
    }

    private fun saveVoiceTranscription(transcription: String) {
        val user = FirebaseAuth.getInstance().currentUser ?: return
        val db = FirebaseFirestore.getInstance()

        val record = hashMapOf(
            "uid" to user.uid,
            "email" to (user.email ?: ""),
            "transcription" to transcription,
            "createdAt" to System.currentTimeMillis()
        )

        db.collection("voice_transcriptions")
            .add(record)
            .addOnFailureListener {
                // Firestore logging is best-effort; do not block the user flow.
            }
    }

    private fun requestTranscription(audioFile: File): String {
        val json = uploadAudioFile(speechToTextUrl, audioFile)
        return json.optString("transcription")
    }

    private fun requestCoachResponse(transcription: String): JSONObject {
        val connection = URL(textCoachUrl).openConnection() as HttpURLConnection
        return try {
            val body = JSONObject()
                .put("text", transcription)
                .toString()

            connection.requestMethod = "POST"
            connection.doOutput = true
            connection.connectTimeout = 30000
            connection.readTimeout = 120000
            connection.setRequestProperty("Content-Type", "application/json")
            connection.outputStream.use { output ->
                output.write(body.toByteArray(Charsets.UTF_8))
            }

            readJsonResponse(connection)
        } finally {
            connection.disconnect()
        }
    }

    private fun uploadAudioFile(urlString: String, audioFile: File): JSONObject {
        val boundary = "FitGeniusBoundary${UUID.randomUUID().toString().replace("-", "")}"
        val connection = URL(urlString).openConnection() as HttpURLConnection

        return try {
            connection.requestMethod = "POST"
            connection.doInput = true
            connection.doOutput = true
            connection.connectTimeout = 30000
            connection.readTimeout = 120000
            connection.setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")

            connection.outputStream.use { output ->
                output.write("--$boundary\r\n".toByteArray(Charsets.UTF_8))
                output.write("Content-Disposition: form-data; name=\"audio\"; filename=\"${audioFile.name}\"\r\n".toByteArray(Charsets.UTF_8))
                output.write("Content-Type: audio/mp4\r\n\r\n".toByteArray(Charsets.UTF_8))
                audioFile.inputStream().use { input ->
                    input.copyTo(output)
                }
                output.write("\r\n--$boundary--\r\n".toByteArray(Charsets.UTF_8))
            }

            readJsonResponse(connection)
        } finally {
            connection.disconnect()
        }
    }

    private fun readJsonResponse(connection: HttpURLConnection): JSONObject {
        val statusCode = connection.responseCode
        val stream = if (statusCode in 200..299) {
            connection.inputStream
        } else {
            connection.errorStream
        }
        val responseBody = stream?.bufferedReader()?.use { it.readText() }.orEmpty()

        if (statusCode !in 200..299) {
            throw IOException("Server returned $statusCode: $responseBody")
        }

        return JSONObject(responseBody)
    }

    private fun playAudioResponse(audioFile: File) {
        try {
            mediaPlayer?.release()
            mediaPlayer = MediaPlayer().apply {
                setDataSource(audioFile.absolutePath)
                setOnCompletionListener { player ->
                    player.release()
                    if (mediaPlayer == player) {
                        mediaPlayer = null
                    }
                }
                prepare()
                start()
            }
        } catch (error: Exception) {
            Toast.makeText(context, "AI response text is ready, but audio playback failed.", Toast.LENGTH_SHORT).show()
        }
    }

    private fun setRecordingUi(recording: Boolean) {
        if (recording) {
            tvMicAction.text = "TAP TO STOP"
            tvMicAction.setTextColor(resources.getColor(R.color.neon_pink, null))
            startWaveAnimation()
        } else {
            tvMicAction.text = "TAP TO SPEAK"
            tvMicAction.setTextColor(resources.getColor(R.color.neon_cyan, null))
            stopWaveAnimation()
        }
    }

    private fun setProcessingUi(processing: Boolean) {
        btnMic.isEnabled = !processing
        btnSend.isEnabled = !processing
        btnAttach.isEnabled = !processing
        tvMicAction.text = if (processing) "PROCESSING..." else "TAP TO SPEAK"
        tvMicAction.setTextColor(resources.getColor(if (processing) R.color.neon_pink else R.color.neon_cyan, null))

        if (processing) {
            startWaveAnimation()
        } else {
            stopWaveAnimation()
        }
    }

    private fun startWaveAnimation() {
        val pulseAnimation = ScaleAnimation(
            1f, 1.4f, 1f, 1.4f,
            ScaleAnimation.RELATIVE_TO_SELF, 0.5f,
            ScaleAnimation.RELATIVE_TO_SELF, 0.5f
        ).apply {
            duration = 400
            repeatCount = ScaleAnimation.INFINITE
            repeatMode = ScaleAnimation.REVERSE
        }
        waveLeft.startAnimation(pulseAnimation)
        waveRight.startAnimation(pulseAnimation)
    }

    private fun stopWaveAnimation() {
        waveLeft.clearAnimation()
        waveRight.clearAnimation()
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == recordAudioPermissionCode) {
            if (grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) {
                startVoiceRecording()
            } else {
                Toast.makeText(context, "Microphone permission is required for AI Coach voice input.", Toast.LENGTH_LONG).show()
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        mediaRecorder?.release()
        mediaRecorder = null
        mediaPlayer?.release()
        mediaPlayer = null
        handler.removeCallbacksAndMessages(null)
    }
}
