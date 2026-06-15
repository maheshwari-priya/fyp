import os

import imageio_ffmpeg
import whisper

ffmpeg_path = imageio_ffmpeg.get_ffmpeg_exe()
os.environ["PATH"] = f"{os.path.dirname(ffmpeg_path)}{os.pathsep}{os.environ.get('PATH', '')}"

_model = None


def _get_model():
    global _model
    if _model is None:
        _model = whisper.load_model("base")
    return _model


def speech_to_text(audio_path: str):

    model = _get_model()
    result = model.transcribe(audio_path)

    return result["text"]
