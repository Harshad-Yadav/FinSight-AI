from pydantic import AliasChoices, Field, model_validator
from pydantic_settings import BaseSettings, SettingsConfigDict


DEFAULT_LLM_BASE_URL = "https://api.openai.com/v1"


class Settings(BaseSettings):
    model_config = SettingsConfigDict(
        env_prefix="FINSIGHT_",
        case_sensitive=False,
        populate_by_name=True,
    )

    service_key: str = "local-ai-service-key-change-me"
    max_upload_bytes: int = 10 * 1024 * 1024
    llm_api_key: str | None = Field(
        default=None,
        validation_alias=AliasChoices("LLM_API_KEY", "FINSIGHT_LLM_API_KEY"),
        repr=False,
    )
    legacy_openai_api_key: str | None = Field(
        default=None,
        validation_alias=AliasChoices("OPENAI_API_KEY", "FINSIGHT_OPENAI_API_KEY"),
        repr=False,
        exclude=True,
    )
    llm_base_url: str = Field(
        default=DEFAULT_LLM_BASE_URL,
        validation_alias=AliasChoices("LLM_BASE_URL", "FINSIGHT_LLM_BASE_URL"),
    )
    llm_model: str | None = Field(
        default=None,
        validation_alias=AliasChoices(
            "LLM_MODEL",
            "FINSIGHT_LLM_MODEL",
            "OPENAI_MODEL",
            "FINSIGHT_OPENAI_MODEL",
        ),
    )
    llm_enabled: bool = Field(
        default=False,
        validation_alias=AliasChoices(
            "LLM_ENABLED",
            "FINSIGHT_LLM_ENABLED",
            "OPENAI_CONTEXT_ENABLED",
            "FINSIGHT_OPENAI_CONTEXT_ENABLED",
        ),
    )

    @model_validator(mode="after")
    def apply_legacy_openai_settings(self):
        is_default_openai = self.llm_base_url.rstrip("/") == DEFAULT_LLM_BASE_URL
        if not self.llm_api_key and is_default_openai:
            self.llm_api_key = self.legacy_openai_api_key
        if not self.llm_model and is_default_openai:
            self.llm_model = "gpt-4.1-mini"
        if self.llm_enabled:
            missing = []
            if not self.llm_api_key:
                missing.append("LLM_API_KEY")
            if not self.llm_model:
                missing.append("LLM_MODEL")
            if missing:
                required = " and ".join(missing)
                raise ValueError(f"LLM_ENABLED=true requires {required} for the configured LLM provider.")
        return self


settings = Settings()
