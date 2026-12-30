import unittest

from web_resources import WEB, pages_html


class DownloadLinkTest(unittest.TestCase):
    html = (WEB / 'index.html').read_text('utf8')
    url = 'https://github.com/MaKZPRoYouTube/schoolsby-pro/releases/download/v1.0.0/Scholar-v1.0.0.apk'
    release = dict(tag_name='v1.0.0', published_at='2026-12-30T00:00:00Z', draft=False,
                   prerelease=False, assets=[dict(state='uploaded', browser_download_url=url)])

    def test_matching_public_asset_enables_direct_download(self):
        page = pages_html(self.html, self.release, '1.0.0')
        self.assertIn('<html lang="ru" data-apk="1.0.0">', page)
        self.assertEqual(self.html, page.replace(' data-apk="1.0.0"', ''))

    def test_missing_or_unpublished_asset_keeps_latest_link(self):
        self.assertNotIn('data-apk=', self.html)
        for change in [dict(tag_name='v1.0.0-beta34'), dict(draft=True), dict(prerelease=True),
                       dict(published_at=None), dict(assets=[]),
                       dict(assets=[dict(state='new', browser_download_url=self.url)]),
                       dict(assets=[dict(state='uploaded', browser_download_url=self.url + '.sha256')])]:
            with self.subTest(change=change):
                self.assertEqual(self.html, pages_html(self.html, {**self.release, **change}, '1.0.0'))
        self.assertEqual(self.html, pages_html(self.html, {}, '1.0.0'))
