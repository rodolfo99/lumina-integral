CREATE TABLE library_clock (
 singleton boolean PRIMARY KEY DEFAULT true CHECK(singleton),
 zone_id text NOT NULL
);
CREATE FUNCTION lumina_zona() RETURNS text LANGUAGE sql STABLE AS $$
 SELECT coalesce((SELECT zone_id FROM library_clock WHERE singleton),'America/Mexico_City')
$$;
CREATE FUNCTION lumina_hoy() RETURNS date LANGUAGE sql STABLE AS $$
 SELECT (CURRENT_TIMESTAMP AT TIME ZONE lumina_zona())::date
$$;
