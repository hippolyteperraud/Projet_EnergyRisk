"""Erreurs du module Python."""


class ErreurMetier(Exception):
    """Erreur prévue, signalée à Java dans le résumé (ok = false) ; la base reste inchangée."""

    def __init__(self, code: str, message: str):
        super().__init__(message)
        self.code = code
