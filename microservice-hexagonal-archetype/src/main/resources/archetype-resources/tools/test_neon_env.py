"""Pruebas de neon_env.py: python -m unittest tools/test_neon_env.py"""
import unittest

import neon_env

POOLED = "postgresql://app_owner:p%40ss@ep-blue-1-pooler.c-2.us-east-1.aws.neon.tech/neondb?sslmode=require&channel_binding=require"
DIRECT = "postgresql://app_owner:p%40ss@ep-blue-1.c-2.us-east-1.aws.neon.tech/neondb?sslmode=require"


class NeonEnvTest(unittest.TestCase):
    def test_variables_whenBothUrls_thenJdbcWithSeparateCredentials(self):
        env = neon_env.variables(POOLED, DIRECT)

        self.assertEqual(
            "jdbc:postgresql://ep-blue-1-pooler.c-2.us-east-1.aws.neon.tech/neondb?sslmode=require&channelBinding=require",
            env["DB_URL"])
        self.assertEqual("jdbc:postgresql://ep-blue-1.c-2.us-east-1.aws.neon.tech/neondb?sslmode=require",
                         env["DB_MIGRATION_URL"])
        self.assertEqual("app_owner", env["DB_USERNAME"])
        self.assertEqual("p@ss", env["DB_PASSWORD"])

    def test_variables_whenNotAPostgresUrl_thenFailsWithoutEchoingIt(self):
        with self.assertRaises(ValueError) as error:
            neon_env.variables("ERROR: secreto", DIRECT)

        self.assertNotIn("secreto", str(error.exception))


if __name__ == "__main__":
    unittest.main()
