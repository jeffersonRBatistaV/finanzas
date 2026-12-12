"""Configuración leída de variables de entorno (prefijo FINANZAS_) o del archivo .env."""

from functools import lru_cache
from zoneinfo import ZoneInfo

from pydantic_settings import BaseSettings, SettingsConfigDict


class Settings(BaseSettings):
    model_config = SettingsConfigDict(env_prefix="FINANZAS_", env_file=".env", extra="ignore")

    db_path: str = "data/finanzas.db"
    api_token_sha256: str = ""
    zona_horaria: str = "America/Santo_Domingo"

    # Actualizaciones de la app: carpeta del APK y hash del token que usa GitHub Actions para subirlo
    # IA de respaldo (DeepSeek u otra API compatible con OpenAI). Sin clave, no se usa.
    ia_api_key: str = ""
    ia_url: str = "https://api.deepseek.com/v1"
    ia_modelo: str = "deepseek-chat"
    ia_max_llamadas_dia: int = 40
    # Chat de la app: mensajes tuyos al día y llamadas totales (cada herramienta es otra llamada)
    ia_chat_mensajes_dia: int = 50
    ia_chat_llamadas_dia: int = 400

    apk_dir: str = "data/apk"
    subida_token_sha256: str = ""

    gmail_client_secret: str = "secrets/client_secret.json"
    gmail_token: str = "secrets/token.json"
    gmail_desde: str = "2026/12/01"

    @property
    def zona(self) -> ZoneInfo:
        return ZoneInfo(self.zona_horaria)


@lru_cache
def get_settings() -> Settings:
    return Settings()
