-- Compatible con el primer inicio y con catálogos de versiones anteriores.
SELECT to_regclass('public.library_compute') IS NOT NULL AS configurado \gset
\if :configurado
SELECT preferred FROM public.library_compute WHERE singleton;
\else
SELECT 'auto';
\endif
