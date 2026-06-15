import base64
import os
import uuid

from fastapi import APIRouter, UploadFile, File
from fastapi.responses import FileResponse

from app.services.ai_coach_service import process_text, process_voice
from app.schemas.voice_schema import TTSRequest
from app.services.stt_service import speech_to_text
from app.services.tts_service import text_to_speech

router = APIRouter()


def audio_json_response(result: dict):
    with open(result["audio_file"], "rb") as audio_file:
        audio_base64 = base64.b64encode(audio_file.read()).decode("utf-8")

    return {
        "response": result["response"],
        "audio_base64": audio_base64,
        "audio_mime_type": "audio/mpeg"
    }


@router.post("/speech-to-text")
async def stt(
    audio: UploadFile = File(...)
):

    safe_name = os.path.basename(audio.filename or "voice_input.m4a")
    request_id = uuid.uuid4().hex
    file_path = f"temp_{request_id}_{safe_name}"

    with open(file_path, "wb") as buffer:
        buffer.write(await audio.read())

    text = speech_to_text(file_path)

    return {
        "transcription": text
    }


@router.post("/text-to-speech")
async def tts(
    request: TTSRequest
):

    request_id = uuid.uuid4().hex
    output_path = f"tts_output_{request_id}.mp3"

    text_to_speech(
        request.text,
        output_path
    )

    return FileResponse(
        output_path,
        media_type="audio/mpeg",
        filename="speech.mp3"
    )


@router.post("/text-coach")
async def text_coach(request: TTSRequest):
    request_id = uuid.uuid4().hex
    output_path = f"coach_response_{request_id}.mp3"
    result = process_text(request.text, output_path)

    return audio_json_response(result)


@router.post("/coach")
async def coach(audio: UploadFile = File(...)):

    safe_name = os.path.basename(audio.filename or "voice_input.m4a")
    request_id = uuid.uuid4().hex
    file_path = f"temp_{request_id}_{safe_name}"
    output_path = f"coach_response_{request_id}.mp3"

    with open(file_path, "wb") as buffer:
        buffer.write(await audio.read())

    result = process_voice(file_path, output_path)
    audio_response = audio_json_response(result)

    return {
        "transcription": result["transcription"],
        "response": audio_response["response"],
        "audio_base64": audio_response["audio_base64"],
        "audio_mime_type": audio_response["audio_mime_type"]
    }
