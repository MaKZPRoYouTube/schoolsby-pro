import subprocess
import unittest
from dataclasses import replace
from unittest.mock import patch

from verify_update import SCHOLAR_CERTIFICATE, inspect_apk, parse_release, verify_update, version_key


BADGING = """package: name='by.schoolbypro' versionCode='35' versionName='1.0.0-beta34' compileSdkVersion='37'
minSdkVersion:'26'
targetSdkVersion:'36'
native-code: 'arm64-v8a' 'armeabi-v7a' 'x86' 'x86_64'
"""
CERTS = f"""Number of signers: 1
Signer #1 certificate DN: CN=Scholar, O=School.by PRO, L=Minsk, C=BY
Signer #1 certificate SHA-256 digest: {SCHOLAR_CERTIFICATE}
Signer #1 public key SHA-256 digest: {'cd' * 32}
"""
CERTS_37 = CERTS.replace("Signer #1", "V2 Signer:")


class ReleaseCheckTest(unittest.TestCase):
    def setUp(self):
        self.previous = parse_release(BADGING, CERTS)
        self.candidate = replace(self.previous, version="1.0.0-rc1", code=36)

    def test_compatible_update_and_older_aapt_output(self):
        old = parse_release(BADGING.replace("minSdkVersion", "sdkVersion"), CERTS)
        self.assertEqual(old, self.previous)
        self.assertEqual(old.certificate, SCHOLAR_CERTIFICATE)
        verify_update(old, self.candidate, "v1.0.0-rc1", previous_tag="v1.0.0-beta34")

    def test_wrong_previous_asset_is_rejected(self):
        with self.assertRaisesRegex(ValueError, "previous APK"):
            verify_update(self.previous, self.candidate, "v1.0.0-rc1", previous_tag="v1.0.0-beta33")

    def test_build_tools_37_v2_signer_matches_older_format(self):
        self.assertEqual(parse_release(BADGING, CERTS_37), self.previous)
        other = parse_release(BADGING, CERTS_37.replace(SCHOLAR_CERTIFICATE, "ef" * 32))
        with self.assertRaisesRegex(ValueError, "certificate differs"):
            verify_update(other, self.candidate, "v1.0.0-rc1")

    def test_both_formats_require_one_signer_and_one_unambiguous_certificate(self):
        for report in (CERTS, CERTS_37):
            for invalid in (
                report.replace("Number of signers: 1", "Number of signers: 2"),
                report.replace("Number of signers: 1", ""),
                report.replace("certificate SHA-256", "public key SHA-256"),
                report + f"V2 Signer: certificate SHA-256 digest: {SCHOLAR_CERTIFICATE}\n",
                report + f"Signer #2 certificate SHA-256 digest: {'ab' * 32}\n",
                report.replace(SCHOLAR_CERTIFICATE, "z" * 64),
            ):
                with self.subTest(report=invalid), self.assertRaisesRegex(ValueError, "certificate"):
                    parse_release(BADGING, invalid)

    def test_architectures_must_be_preserved_in_the_universal_apk(self):
        self.assertEqual(self.previous.abis, {"arm64-v8a", "armeabi-v7a", "x86", "x86_64"})
        with self.assertRaisesRegex(ValueError, "native ABIs"):
            parse_release(BADGING.split("native-code:")[0], CERTS)
        candidate = replace(self.candidate, abis=self.candidate.abis - {"armeabi-v7a"})
        with self.assertRaisesRegex(ValueError, "armeabi-v7a"):
            verify_update(self.previous, candidate, "v1.0.0-rc1")
        verify_update(self.previous, replace(self.candidate, abis=self.candidate.abis | {"riscv64"}), "v1.0.0-rc1")

    @patch("verify_update.shutil.which", side_effect=lambda name: name)
    @patch("verify_update.subprocess.check_output")
    def test_failed_signature_or_alignment_stops_inspection(self, run, which):
        run.side_effect = [subprocess.CalledProcessError(1, "apksigner")]
        with self.assertRaises(subprocess.CalledProcessError):
            inspect_apk("previous.apk")
        run.assert_called_once_with(["apksigner", "verify", "--verbose", "--print-certs", "previous.apk"], encoding="utf-8")
        run.side_effect = [CERTS, BADGING, subprocess.CalledProcessError(1, "zipalign")]
        with self.assertRaises(subprocess.CalledProcessError):
            inspect_apk("candidate.apk", check_alignment=True)
        run.assert_called_with(["zipalign", "-c", "-P", "16", "4", "candidate.apk"], encoding="utf-8")

    def test_debug_and_foreign_packages_are_rejected(self):
        for badging in (BADGING + "application-debuggable\n", BADGING.replace("by.schoolbypro", "other")):
            with self.assertRaisesRegex(ValueError, "by.schoolbypro"):
                parse_release(badging, CERTS)
        with self.assertRaisesRegex(ValueError, "debug key"):
            parse_release(BADGING, CERTS.replace("CN=Scholar", "CN=Android Debug"))

    def test_incomplete_or_ambiguous_reports_are_rejected(self):
        for certificates in ("", CERTS.replace(SCHOLAR_CERTIFICATE, "ab"), CERTS + CERTS.replace("#1", "#2")):
            with self.assertRaisesRegex(ValueError, "certificate"):
                parse_release(BADGING, certificates)
        with self.assertRaisesRegex(ValueError, "minimum SDK"):
            parse_release(BADGING.splitlines()[0], CERTS)

    def test_same_name_with_a_different_signing_certificate_is_rejected(self):
        previous = parse_release(BADGING, CERTS.replace(SCHOLAR_CERTIFICATE, "ef" * 32))
        with self.assertRaisesRegex(ValueError, "certificate differs"):
            verify_update(previous, self.candidate, "v1.0.0-rc1")

    def test_matching_unofficial_certificates_are_rejected(self):
        old = replace(self.previous, certificate="ef" * 32)
        new = replace(self.candidate, certificate=old.certificate)
        with self.assertRaisesRegex(ValueError, "official Scholar"):
            verify_update(old, new, "v1.0.0-rc1")

    def test_higher_code_does_not_allow_older_or_invisible_versions(self):
        for version in ("1.0.0-beta34", "1.0.0-beta9", "1.0.0-rc", "1.0.0-rc2147483648", "2.0.0-debug"):
            with self.subTest(version=version), self.assertRaises(ValueError):
                verify_update(self.previous, replace(self.candidate, version=version), f"v{version}")

    def test_versions_sort_as_in_the_app(self):
        versions = ("1.0.0-alpha2", "1.0.0-beta34", "1.0.0-rc1", "1.0.0-rc10", "1.0.0", "1.0.1-alpha1")
        for old, new in zip(versions, versions[1:]):
            self.assertLess(version_key(old), version_key(new))

    def test_changed_sdk_reused_code_and_wrong_tag_are_rejected(self):
        for change in ({"min_sdk": 27}, {"code": 35}, {"code": 34}, {"version": "1.0.0"}):
            with self.subTest(change=change), self.assertRaises(ValueError):
                verify_update(self.previous, replace(self.candidate, **change), "v1.0.0-rc1")
