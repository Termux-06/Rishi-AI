"""Future-ready interfaces. Implementations are intentionally local/provider-neutral."""
from abc import ABC, abstractmethod
from typing import Iterable


class SpeechEngine(ABC):
    @abstractmethod
    def transcribe(self, audio_path: str) -> str: ...

    @abstractmethod
    def synthesize(self, text: str, output_path: str) -> None: ...


class MemoryStore(ABC):
    @abstractmethod
    def add(self, text: str, metadata: dict | None = None) -> None: ...

    @abstractmethod
    def search(self, query: str, k: int = 5) -> list[str]: ...


class Tool(ABC):
    @property
    @abstractmethod
    def name(self) -> str: ...

    @abstractmethod
    def run(self, **kwargs): ...


class Retriever(ABC):
    @abstractmethod
    def retrieve(self, query: str, k: int = 5) -> list[str]: ...
