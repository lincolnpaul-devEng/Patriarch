-- =============================================================================
-- Migration: Purge leftover integration test profiles, servers, and artifacts
-- Strictly preserves all real user profiles and real servers (e.g. Business Monks).
-- =============================================================================

-- 1. Child rows of integration-test servers (`srv_test_integration_%`)
DELETE FROM public.server_invites
WHERE server_id LIKE 'srv_test_integration_%';

DELETE FROM public.server_rules
WHERE server_id LIKE 'srv_test_integration_%';

DELETE FROM public.server_channels
WHERE server_id LIKE 'srv_test_integration_%';

DELETE FROM public.server_members
WHERE server_id LIKE 'srv_test_integration_%'
   OR user_id LIKE 'STD-TEST-%'
   OR user_id LIKE 'STD-PEER-%';

DELETE FROM public.server_bans
WHERE server_id LIKE 'srv_test_integration_%'
   OR user_id LIKE 'STD-TEST-%'
   OR user_id LIKE 'STD-PEER-%';

DELETE FROM public.server_boosts
WHERE server_id LIKE 'srv_test_integration_%'
   OR user_id LIKE 'STD-TEST-%';

DELETE FROM public.server_reports
WHERE server_id LIKE 'srv_test_integration_%';

DELETE FROM public.server_audit_logs
WHERE server_id LIKE 'srv_test_integration_%';

DELETE FROM public.server_member_settings
WHERE server_id LIKE 'srv_test_integration_%'
   OR user_id LIKE 'STD-TEST-%';

DELETE FROM public.per_server_profiles
WHERE server_id LIKE 'srv_test_integration_%'
   OR user_id LIKE 'STD-TEST-%';

DELETE FROM public.channel_read_states
WHERE server_id LIKE 'srv_test_integration_%'
   OR user_id LIKE 'STD-TEST-%';

DELETE FROM public.campus_server_channel_messages
WHERE server_id LIKE 'srv_test_integration_%'
   OR sender_id LIKE 'STD-TEST-%';

-- 2. Integration test servers themselves
DELETE FROM public.servers
WHERE id LIKE 'srv_test_integration_%'
  AND owner_id LIKE 'STD-TEST-%';

-- 3. Integration test friend rows
DELETE FROM public.campus_friends
WHERE user_id LIKE 'STD-TEST-%'
   OR friend_user_id LIKE 'STD-TEST-%'
   OR user_id LIKE 'test_student_%@campus.ac.ke'
   OR friend_user_id LIKE 'test_student_%@campus.ac.ke';

-- 4. Synthetic Integration Test Student profiles (strictly unlinked user_id IS NULL)
DELETE FROM public.campusprofile
WHERE user_id IS NULL
  AND (
      student_id LIKE 'STD-TEST-%'
      OR university_email LIKE 'test_student_%@campus.ac.ke'
      OR full_name = 'Integration Test Student'
  );
