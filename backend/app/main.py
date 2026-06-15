from fastapi import FastAPI
from app.api.voice import router as voice_router

app = FastAPI(
    title="FitGenius API"
)

@app.get("/")
def root():
    return {
        "message": "Welcome to FitGenius App"
    }

app.include_router(
    voice_router,
    prefix="/voice",
    tags=["Voice"]
)