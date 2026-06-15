from google import genai
from google.genai import types
from dotenv import load_dotenv
import os

load_dotenv()

client = genai.Client(
    api_key=os.getenv("GEMINI_API_KEY")
)

SYSTEM_PROMPT = (
    "You are FitGenius, an expert AI fitness coach. "
    "Your role is to help users with personalized workout plans, exercise form guidance, "
    "nutrition advice, recovery strategies, and overall fitness motivation. "
    "Always respond in a friendly, encouraging, and professional tone. "
    "Keep your answers concise and actionable. "
    "If a user asks something unrelated to health or fitness, politely redirect them "
    "back to fitness topics. "
    "Never provide medical diagnoses — recommend consulting a healthcare professional "
    "for medical concerns."
)


def ask_gemini(prompt: str) -> str:

    response = client.models.generate_content(
        model="gemini-2.5-flash",
        contents=prompt,
        config=types.GenerateContentConfig(
            system_instruction=SYSTEM_PROMPT
        )
    )

    if response.text is None:
        return "I'm sorry, I couldn't generate a response right now. Please try rephrasing your question."

    return response.text