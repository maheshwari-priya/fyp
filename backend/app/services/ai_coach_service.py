from app.services.stt_service import speech_to_text
from app.services.gemini_service import ask_gemini
from app.services.tts_service import text_to_speech


def process_text(user_text: str, output_audio: str = "coach_response.mp3"):
    ai_response = ask_gemini(user_text)

    text_to_speech(
        ai_response,
        output_audio
    )

    return {
        "response": ai_response,
        "audio_file": output_audio
    }


def process_voice(audio_path: str, output_audio: str = "coach_response.mp3"):

    # Step 1: Speech to text
    user_text = speech_to_text(audio_path)

    # Step 2: Text to Gemini
    text_result = process_text(user_text, output_audio)

    return {
        "transcription": user_text,
        "response": text_result["response"],
        "audio_file": text_result["audio_file"]
    }
