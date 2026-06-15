from gtts import gTTS

def text_to_speech(text: str, output_path: str):

    tts = gTTS(text=text)

    tts.save(output_path)

    return output_path