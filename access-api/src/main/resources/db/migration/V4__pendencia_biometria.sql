-- O job das pendências (CMP-14) procura as vencidas a cada 60 s.
CREATE INDEX pendencia_biometria_proxima ON pendencia_biometria (proxima_tentativa);
