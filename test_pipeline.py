import json, tempfile, unittest
from datetime import datetime, timezone
from pathlib import Path
from unittest import mock
import pipeline as p

BODY = " ".join(f"Sentence number {i} says the river rose sharply after heavy rain." for i in range(40))
RSS = b"""\xef\xbb\xbf<?xml version="1.0"?><rss><channel>
<item><title>River rises after rain</title><link>https://x.test/a?utm=1</link>
<pubDate>Tue, 29 Dec 2026 10:00:00 +0600</pubDate></item></channel></rss>"""
SITEMAP = b"""<urlset xmlns="http://www.sitemaps.org/schemas/sitemap/0.9" xmlns:news="http://www.google.com/schemas/sitemap-news/0.9">
<url><loc>https://x.test/b</loc><news:news><news:publication_date>2026-12-29T04:00:00+00:00</news:publication_date>
<news:title>Second story</news:title></news:news></url></urlset>"""

def question(i, **kw):
    return dict({"type": "inference", "question": f"Q{i}?", "evidence": "the river rose sharply",
                 "options": ["a", "b", "c", "d"], "answer": 0, "explanation": "because",
                 "why_wrong": ["", "x", "y", "z"]}, **kw)

def fake_ai(system, user):
    if system == p.CHECKER:
        qs = json.loads(user.split("QUESTIONS:\n")[1])
        return {"answers": [q["options"].index("a") for q in qs]}
    return {"category": "Environment", "difficulty": "Beginner", "summary": "Water levels went up.",
            "questions": [question(i) for i in range(7)], "vocabulary": [{"word": "sharply", "meaning": "quickly"}]}

class Tests(unittest.TestCase):
    def test_feeds(self):
        self.assertEqual(p.parse_feed(RSS)[0]["url"], "https://x.test/a")
        self.assertEqual(p.parse_feed(SITEMAP)[0]["title"], "Second story")

    def test_rejects_bad_questions(self):
        self.assertTrue(p.valid_question(question(1), BODY))
        for bad in ({"evidence": "invented quote"}, {"options": ["a", "a", "b", "c"]},
                    {"answer": 4}, {"why_wrong": ["", "", "y", "z"]}):
            self.assertFalse(p.valid_question(question(1, **bad), BODY), bad)

    def test_checker_disagreement_blocks_publication(self):
        def wrong(system, user):
            return {"answers": [-1] * 7} if system == p.CHECKER else fake_ai(system, user)
        with mock.patch.object(p, "ask_ai", wrong), self.assertRaises(ValueError):
            p.make_quiz("t", BODY)

    def test_run_publishes_once_and_never_stores_body(self):
        cfg = {"max_new_per_run": 3, "max_new_per_day": 12, "max_age_hours": 36, "min_words": 250,
               "max_attempts": 3, "verify_answers": True, "keep_articles": 500,
               "sources": [{"name": "Test", "enabled": True, "feeds": ["https://x.test/feed"]}]}
        page = f'<meta property="og:image" content="/pic.jpg">' + f"<article><p>{BODY}</p></article>"
        get = lambda url: mock.Mock(content=RSS, text=page)
        now = datetime(2026, 12, 29, 9, tzinfo=timezone.utc)
        with tempfile.TemporaryDirectory() as d, mock.patch.object(p, "DATA", Path(d)), \
             mock.patch.object(p, "get", get), mock.patch.object(p, "allowed", lambda u: True), \
             mock.patch.object(p, "ask_ai", fake_ai):
            self.assertEqual(p.run(cfg, now), 0)
            self.assertEqual(p.run(cfg, now), 0)
            index = json.loads((Path(d) / "index.json").read_text())
            self.assertEqual(len(index), 1)
            self.assertEqual(index[0]["image"], "https://x.test/pic.jpg")
            stored = (Path(d) / "articles" / f"{index[0]['id']}.json").read_text()
            self.assertNotIn("Sentence number 5", stored)

class NewTests(unittest.TestCase):
    def test_front_page_links(self):
        html = ('<a href="/news/bank-raises-rate-to-fight-inflation-12">Bank raises rate to fight inflation</a>'
                '<a href="/videos/a-b-c-d-e">A video about many things</a><a href="/about">About us page here</a>')
        links = p.article_links(html, "https://www.x.test/")
        self.assertEqual([l["url"] for l in links], ["https://www.x.test/news/bank-raises-rate-to-fight-inflation-12"])

    def test_full_text_needs_permission_and_keeps_paragraphs(self):
        page = f"<article><h2>Part one</h2><p>{BODY}</p><p>Second paragraph.</p></article>"
        self.assertEqual([b["t"] for b in p.blocks(page)], ["h", "p", "p"])
        with tempfile.TemporaryDirectory() as d, mock.patch.object(p, "DATA", Path(d)), \
             mock.patch.object(p, "allowed", lambda u: True), \
             mock.patch.object(p, "get", lambda u: mock.Mock(text=page)):
            path = Path(d) / "articles" / "1.json"
            index = [{"id": "1", "source": "Test", "url": "https://x.test/a"}]
            p.save(path, {"id": "1"})
            p.sync_full_text({"sources": [{"name": "Test"}]}, index)
            self.assertNotIn("body", p.load(path, {}))
            p.sync_full_text({"sources": [{"name": "Test", "full_text_permission": "email 1 Jan"}]}, index)
            self.assertEqual(len(p.load(path, {})["body"]), 3)
            p.sync_full_text({"sources": [{"name": "Test"}]}, index)
            self.assertNotIn("body", p.load(path, {}))

    def test_teaser_article_does_not_hide_the_story(self):
        page = ('<article><a href="/x">Another story</a></article>'
                f'<div class="article-body"><div><p>{BODY}</p></div></div>')
        self.assertEqual(p.extract(page)[0], BODY.strip())
        self.assertEqual(len(p.blocks(page)), 1)


if __name__ == "__main__":
    unittest.main()
