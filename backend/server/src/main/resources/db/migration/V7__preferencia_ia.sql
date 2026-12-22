-- La web guarda la preferencia. El iniciador aplica los permisos al crear los contenedores.
CREATE TABLE library_compute (
  singleton boolean PRIMARY KEY DEFAULT true CHECK (singleton),
  preferred varchar(12) NOT NULL DEFAULT 'auto'
      CHECK (preferred IN ('auto','base','cpu','amd','nvidia'))
);
INSERT INTO library_compute DEFAULT VALUES;
