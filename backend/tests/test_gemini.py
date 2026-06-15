from app.services.gemini_service import ask_gemini

response = ask_gemini(
    "Can you write a python script to scrape a website?"
)

print(response)
