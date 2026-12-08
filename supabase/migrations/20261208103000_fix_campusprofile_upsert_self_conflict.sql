-- Fix BEFORE INSERT/UPDATE email validation trigger on public.campusprofile so
-- PostgREST UPSERT (which assigns a candidate UUID before ON CONFLICT DO UPDATE)
-- does not self-conflict when another row with the same user_id owns that email.
CREATE OR REPLACE FUNCTION public.normalize_and_validate_campusprofile_email()
RETURNS TRIGGER
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE
    v_auth_email TEXT;
BEGIN
    IF NEW.user_id IS NULL THEN
        RAISE EXCEPTION 'A valid authenticated user_id is required'
            USING ERRCODE = '23502';
    END IF;

    NEW.university_email := LOWER(BTRIM(COALESCE(NEW.university_email, '')));

    IF NEW.university_email = '' THEN
        SELECT LOWER(BTRIM(COALESCE(u.email, '')))
        INTO v_auth_email
        FROM auth.users AS u
        WHERE u.id = NEW.user_id;

        IF v_auth_email IS NOT NULL AND v_auth_email <> '' THEN
            NEW.university_email := v_auth_email;
        END IF;
    END IF;

    IF NEW.university_email = '' OR POSITION('@' IN NEW.university_email) <= 1 THEN
        RAISE EXCEPTION 'A valid email address is required'
            USING ERRCODE = '23514';
    END IF;

    IF EXISTS (
        SELECT 1
        FROM public.campusprofile AS other
        WHERE other.id IS DISTINCT FROM NEW.id
          AND other.user_id IS DISTINCT FROM NEW.user_id
          AND LOWER(BTRIM(other.university_email)) = NEW.university_email
    ) THEN
        RAISE EXCEPTION 'An account with this email already exists'
            USING ERRCODE = '23505';
    END IF;

    RETURN NEW;
END;
$$;
