package org.gelecekbilimde.scienceplatform.feed.service;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;

class FeedParserTest {

	private final FeedParser parser = new FeedParser();

	@Test
	void givenRss2Feed_whenParse_thenItemsWithCleanSummaryAndImage() throws Exception {
		String rss = """
			<?xml version="1.0" encoding="UTF-8"?>
			<rss version="2.0">
			  <channel>
			    <title>Örnek Bilim</title>
			    <link>https://example.org</link>
			    <description>Örnek</description>
			    <item>
			      <title>Kara deliklerin &amp; galaksilerin evrimi</title>
			      <link>https://example.org/kara-delik</link>
			      <description><![CDATA[<p><img src="https://example.org/img.jpg"/>Yeni bir <b>çalışma</b> gösteriyor ki...</p>]]></description>
			      <category>Astronomi</category>
			      <pubDate>Sun, 29 Nov 2026 10:00:00 GMT</pubDate>
			    </item>
			    <item>
			      <title>Bağlantısı olmayan içerik</title>
			      <description>atlanmalı</description>
			    </item>
			  </channel>
			</rss>
			""";

		List<FeedParser.ParsedFeedItem> items = parser.parse(stream(rss));

		Assertions.assertEquals(1, items.size());
		FeedParser.ParsedFeedItem item = items.get(0);
		Assertions.assertEquals("Kara deliklerin & galaksilerin evrimi", item.title());
		Assertions.assertEquals("https://example.org/kara-delik", item.url());
		Assertions.assertEquals("Yeni bir çalışma gösteriyor ki...", item.summary());
		Assertions.assertEquals("https://example.org/img.jpg", item.imageUrl());
		Assertions.assertEquals(Instant.parse("2026-11-29T10:00:00Z"), item.publishedAt());
		Assertions.assertEquals("Astronomi", item.categoriesText());
	}

	@Test
	void givenYoutubeAtomFeed_whenParse_thenThumbnailAndDescriptionFromMediaGroup() throws Exception {
		String atom = """
			<?xml version="1.0" encoding="UTF-8"?>
			<feed xmlns:yt="http://www.youtube.com/xml/schemas/2015" xmlns:media="http://search.yahoo.com/mrss/" xmlns="http://www.w3.org/2005/Atom">
			  <title>Gelecek Bilimde</title>
			  <entry>
			    <id>yt:video:abc123</id>
			    <yt:videoId>abc123</yt:videoId>
			    <title>Kuantum Dolanıklık Nedir?</title>
			    <link rel="alternate" href="https://www.youtube.com/watch?v=abc123"/>
			    <published>2026-11-28T18:00:00+00:00</published>
			    <updated>2026-11-28T19:00:00+00:00</updated>
			    <media:group>
			      <media:title>Kuantum Dolanıklık Nedir?</media:title>
			      <media:content url="https://www.youtube.com/v/abc123" type="application/x-shockwave-flash" width="640" height="390"/>
			      <media:thumbnail url="https://i4.ytimg.com/vi/abc123/hqdefault.jpg" width="480" height="360"/>
			      <media:description>Bu videoda kuantum dolanıklığı anlatıyoruz.</media:description>
			    </media:group>
			  </entry>
			</feed>
			""";

		List<FeedParser.ParsedFeedItem> items = parser.parse(stream(atom));

		Assertions.assertEquals(1, items.size());
		FeedParser.ParsedFeedItem item = items.get(0);
		Assertions.assertEquals("https://www.youtube.com/watch?v=abc123", item.url());
		Assertions.assertEquals("https://i4.ytimg.com/vi/abc123/hqdefault.jpg", item.imageUrl());
		Assertions.assertEquals("Bu videoda kuantum dolanıklığı anlatıyoruz.", item.summary());
		Assertions.assertEquals(Instant.parse("2026-11-28T18:00:00Z"), item.publishedAt());
	}

	@Test
	void givenLongText_whenTruncate_thenCutAtWordBoundaryWithEllipsis() {
		String text = "kelime ".repeat(100).strip();

		String truncated = FeedParser.truncate(text, 50);

		Assertions.assertTrue(truncated.length() <= 50);
		Assertions.assertTrue(truncated.endsWith("kelime…"));
	}

	@Test
	void givenFeedWithDoctype_whenParse_thenRejected() {
		String xxe = """
			<?xml version="1.0"?>
			<!DOCTYPE rss [<!ENTITY xxe SYSTEM "file:///etc/passwd">]>
			<rss version="2.0"><channel><title>&xxe;</title></channel></rss>
			""";

		Assertions.assertThrows(Exception.class, () -> parser.parse(stream(xxe)));
	}

	private static ByteArrayInputStream stream(String xml) {
		return new ByteArrayInputStream(xml.strip().getBytes(StandardCharsets.UTF_8));
	}

}
