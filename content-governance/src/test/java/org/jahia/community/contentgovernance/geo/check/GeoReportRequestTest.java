package org.jahia.community.contentgovernance.geo.check;

import org.jahia.community.contentgovernance.geo.spi.GeoReportWriter;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;

import javax.jcr.RepositoryException;
import java.io.IOException;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class GeoReportRequestTest {

    private static final String ANSWER = "{\"summary\":\"Readable.\",\"verdict\":\"partial\",\"compliance\":[],"
            + "\"priorities\":[],\"quickWins\":[],\"roadmap\":{}}";

    @Test
    void theReportAsksTheWriterForItsOwnSiteAndStoresTheAnswer() throws Exception {
        GeoReportWriter writer = mock(GeoReportWriter.class);
        when(writer.write(anyString(), anyString()))
                .thenReturn(new GeoReportWriter.Answer(ANSWER, true, "mistral", "mistral-small", 900, 300, 0.0042));
        try (MockedStatic<ScanStore> store = mockStatic(ScanStore.class);
             MockedStatic<Languages> languages = mockStatic(Languages.class);
             MockedStatic<StructuredData> schema = mockStatic(StructuredData.class)) {
            stubMeasurements(store, languages, schema);

            JSONObject report = GeoReport.generate("/sites/acme", "en", "fr", "https://acme.example", writer);

            ArgumentCaptor<String> digest = ArgumentCaptor.forClass(String.class);
            verify(writer).write(eq("acme"), digest.capture());
            assertThat(digest.getValue()).startsWith("REPORT LANGUAGE: French").contains("SITE: /sites/acme");
            assertThat(report.getString("summary")).isEqualTo("Readable.");
            assertThat(report.getString("provider")).isEqualTo("mistral");
            assertThat(report.getString("model")).isEqualTo("mistral-small");
            assertThat(report.getBoolean("truncated")).isTrue();
            assertThat(report.getJSONObject("usage").getDouble("cost")).isEqualTo(0.0042);
            store.verify(() -> ScanStore.saveReport(eq("/sites/acme"), eq("en"), any()));
        }
    }

    @Test
    void aWriterThatWritesNoReportStoresNothing() throws Exception {
        GeoReportWriter writer = mock(GeoReportWriter.class);
        when(writer.write(anyString(), anyString())).thenThrow(
                new GeoReportWriter.Failure(GeoReportWriter.Failure.Reason.QUOTA, "too many calls", null));
        try (MockedStatic<ScanStore> store = mockStatic(ScanStore.class);
             MockedStatic<Languages> languages = mockStatic(Languages.class);
             MockedStatic<StructuredData> schema = mockStatic(StructuredData.class)) {
            stubMeasurements(store, languages, schema);

            assertThatThrownBy(() -> GeoReport.generate("/sites/acme", "en", "en", "https://acme.example", writer))
                    .isInstanceOf(GeoReportWriter.Failure.class);
            store.verify(() -> ScanStore.saveReport(any(), any(), any()), never());
        }
    }

    private static void stubMeasurements(MockedStatic<ScanStore> store, MockedStatic<Languages> languages,
            MockedStatic<StructuredData> schema) {
        store.when(() -> ScanStore.read("/sites/acme", "en")).thenReturn(new JSONObject());
        languages.when(() -> Languages.check("/sites/acme")).thenThrow(new RepositoryException("not here"));
        schema.when(() -> StructuredData.coverage(any(), any(), any(), any()))
                .thenThrow(new RepositoryException("not here"));
    }

    /**
     * What the writer is given: the digest of every stored measurement, in plain lines a model reads. The reports
     * of the scan are read back under the keys their writers use, so a renamed key shows here as a section that
     * says nothing.
     */
    @Nested
    class Digest {

        private String digest(JSONObject state, JSONObject languagesReport, JSONObject schemaReport,
                String reportLanguage) throws Exception {
            GeoReportWriter writer = mock(GeoReportWriter.class);
            when(writer.write(anyString(), anyString()))
                    .thenReturn(new GeoReportWriter.Answer(ANSWER, false, "p", "m", 1, 1, null));
            try (MockedStatic<ScanStore> store = mockStatic(ScanStore.class);
                 MockedStatic<Languages> languages = mockStatic(Languages.class);
                 MockedStatic<StructuredData> schema = mockStatic(StructuredData.class)) {
                store.when(() -> ScanStore.read("/sites/acme", "en")).thenReturn(state);
                if (languagesReport == null) {
                    languages.when(() -> Languages.check("/sites/acme")).thenThrow(new RepositoryException("x"));
                } else {
                    languages.when(() -> Languages.check("/sites/acme")).thenReturn(languagesReport);
                }
                if (schemaReport == null) {
                    schema.when(() -> StructuredData.coverage(any(), any(), any(), any()))
                            .thenThrow(new RepositoryException("x"));
                } else {
                    schema.when(() -> StructuredData.coverage(any(), any(), any(), any())).thenReturn(schemaReport);
                }
                JSONObject report = GeoReport.generate("/sites/acme", "en", reportLanguage, "https://acme.example", writer);
                assertThat(report.has("usage")).isTrue();
            }
            ArgumentCaptor<String> text = ArgumentCaptor.forClass(String.class);
            verify(writer).write(eq("acme"), text.capture());
            return text.getValue();
        }

        @Test
        void aSiteNeverScannedSaysSoInEverySection() throws Exception {
            String text = digest(new JSONObject(), null, null, "zh_CN");

            assertThat(text).startsWith("REPORT LANGUAGE: Chinese (zh_CN)\n")
                    .contains("SITE: /sites/acme  CONTENT LANGUAGE: en\n", "PUBLIC BASE: https://acme.example\n",
                            "no scan has run yet: no per-page findings are available\n",
                            "== SITEMAP vs PUBLISHED PAGES ==\nnot checked yet\n",
                            "== INTERNAL LINKS ==\nnot measured yet (built by the site scan)\n",
                            "== PUBLIC ADDRESSES (vanity urls) ==\nnot measured yet\n",
                            "== llms.txt ==\nnot measured yet\n", "== FRESHNESS ==\nnot measured yet\n",
                            "== LANGUAGES ==\ncould not be measured: RepositoryException\n",
                            "could not be measured: RepositoryException\n");
        }

        @Test
        void everyStoredReportIsReadUnderTheKeysItsWriterUses() throws Exception {
            JSONArray failures = new JSONArray();
            for (int i = 0; i < 30; i++) {
                failures.put(new JSONObject().put("path", "/sites/acme/home/p" + i).put("title", "P" + i)
                        .put("failed", new JSONArray().put("guestReadable").put("noCanonical")));
            }
            JSONObject state = new JSONObject()
                    .put("run", new JSONObject()
                            .put("aggregate", new JSONObject().put("percent", 72).put("scored", 40).put("pages", 41)
                                    .put("unreadable", 2).put("criticalPages", 3)
                                    .put("failCounts", new JSONObject().put("guestReadable", 2))
                                    .put("severities", new JSONObject().put("guestReadable", "critical"))
                                    .put("sections", new JSONArray().put(new JSONObject().put("section", "news")
                                            .put("percent", 60).put("pages", 12)))
                                    .put("templates", new JSONArray().put(new JSONObject().put("template", "article")
                                            .put("pages", 12)
                                            .put("fromTemplate", new JSONArray().put(new JSONObject()
                                                    .put("check", "noCanonical").put("pages", 12)))
                                            .put("fromPages", new JSONArray().put(new JSONObject()
                                                    .put("check", "thin").put("pages", 1))))))
                            .put("previous", new JSONObject().put("percent", 65))
                            .put("failures", failures))
                    .put("sitemap", new JSONObject().put("present", true).put("entries", 50).put("published", 41)
                            .put("agrees", false).put("missing", new JSONArray()
                                    .put(new JSONObject().put("path", "/a")).put(new JSONObject().put("path", "/b"))
                                    .put(new JSONObject().put("path", "/c")).put(new JSONObject().put("path", "/d"))
                                    .put(new JSONObject().put("path", "/e")).put(new JSONObject().put("path", "/f"))
                                    .put(new JSONObject().put("path", "/g")))
                            .put("unknown", new JSONArray().put(new JSONObject().put("loc", "https://acme.example/x"))))
                    .put("links", new JSONObject().put("pages", 41).put("pagesRead", 39)
                            .put("orphans", new JSONArray().put(new JSONObject().put("path", "/orphan"))))
                    .put("vanity", new JSONObject().put("total", 3).put("agrees", false)
                            .put("duplicates", new JSONArray().put(new JSONObject().put("url", "/about"))))
                    .put("llms", new JSONObject().put("present", true).put("listed", 9).put("outdated", true)
                            .put("stale", new JSONArray().put(new JSONObject().put("path", "/gone"))))
                    .put("freshness", new JSONObject().put("total", 40).put("undated", 1).put("staleDays", 365)
                            .put("distribution", new JSONArray().put(new JSONObject().put("label", "month").put("count", 4)))
                            .put("byType", new JSONArray().put(new JSONObject().put("name", "jnt:news").put("count", 5)
                                    .put("newest", 400).put("stale", true)))
                            .put("bySection", new JSONArray()));
            JSONObject languagesReport = new JSONObject().put("total", 41).put("measured", 1).put("unmeasured", 1)
                    .put("rows", new JSONArray()
                            .put(new JSONObject().put("language", "en").put("translated", 41).put("coverage", 100)
                                    .put("published", 40).put("scored", true).put("percent", 72))
                            .put(new JSONObject().put("language", "zh_CN").put("translated", 3).put("coverage", 7)
                                    .put("published", 0).put("scored", false)));
            JSONObject schemaReport = new JSONObject().put("total", 41).put("mappedItems", 30).put("completeItems", 20)
                    .put("types", new JSONArray()
                            .put(new JSONObject().put("nodeType", "jnt:event").put("count", 10).put("mapped", true)
                                    .put("schemaType", "Event").put("missing", new JSONArray().put("startDate").put("location")))
                            .put(new JSONObject().put("nodeType", "acme:thing").put("count", 11).put("mapped", false)));

            String text = digest(state, languagesReport, schemaReport, "fr");

            assertThat(text).startsWith("REPORT LANGUAGE: French (fr)\n").contains(
                    "score percent: 72  pages scored: 40 of 41  unreadable pages: 2  pages with a critical failure: 3\n",
                    "previous score percent: 65\n",
                    "  guestReadable: 2 (critical)\n",
                    "  news: 60% over 12 pages\n",
                    // The template's fault only, never what merely happens on some of its pages.
                    "  template article (12 pages): noCanonical x12\n",
                    "pages with findings (path | title | failing check ids), worst first, up to 25 of 30:\n",
                    "  /sites/acme/home/p0 | P0 | guestReadable,noCanonical\n",
                    "entries: 50  published pages: 41  agrees: false\n",
                    "  published pages missing from the sitemap: 7 e.g. /a, /b, /c, /d, /e, /f\n",
                    "  sitemap entries resolving to nothing: 1 e.g. https://acme.example/x\n",
                    "  entries whose page says noindex: 0\n",
                    "pages: 41  pages whose HTML was read: 39\n",
                    "  orphan pages (no inbound link at all): 1 e.g. /orphan\n",
                    "vanity urls: 3  agrees: false\n",
                    "  pages live on several addresses: 1 e.g. /about\n",
                    // "outdated" is the boolean and "stale" the list, as LlmsFreshness writes them.
                    "served: true  listed pages: 9  stale: true\n",
                    "  listed links that no longer lead to a published page: 1 e.g. /gone\n",
                    "dated items: 40  undated: 1  threshold days: 365\n",
                    "age distribution (bucket: items): month=4\n",
                    "  jnt:news: 5, 400 days, PAST THRESHOLD\n",
                    "items in the site: 41  languages measured by a scan: 1  not yet measured: 1\n",
                    "  en: translated 41 of 41 (100% coverage), published 40, readiness score 72%\n",
                    "  zh_CN: translated 3 of 41 (7% coverage), published 0, readiness score not measured\n",
                    "items: 41  mapped: 30  able to emit complete JSON-LD: 20\n",
                    "  jnt:event: 10, Event, missing startDate,location\n",
                    "  acme:thing: 11, NOT MAPPED\n")
                    .doesNotContain("thin x1", "/sites/acme/home/p25 ", "\nby section:");
        }

        @Test
        void aSitemapThatIsNotServedSaysWhatCameBack() throws Exception {
            JSONObject state = new JSONObject().put("sitemap", new JSONObject().put("present", false).put("status", "404"));

            assertThat(digest(state, null, null, "en")).contains("no sitemap.xml is served (404)\n");
        }

        @Test
        void aDigestLongerThanTheModelTakesIsCutAndSaysSo() throws Exception {
            JSONArray sections = new JSONArray();
            for (int i = 0; i < 2000; i++) {
                sections.put(new JSONObject().put("section", "section-" + i).put("percent", 50).put("pages", 1));
            }
            JSONObject state = new JSONObject().put("run", new JSONObject()
                    .put("aggregate", new JSONObject().put("sections", sections)));

            String text = digest(state, null, null, "en");

            assertThat(text).endsWith("\n[digest cut at 14000 characters]\n");
            assertThat(text.length()).isEqualTo(14_000 + "\n[digest cut at 14000 characters]\n".length());
        }
    }

    /**
     * What a model answers is untrusted: the parse keeps the fields the dashboard shows, in their closed
     * vocabularies and bounded lengths, and pages the digest named, never paths a model made up.
     */
    @Nested
    class Parse {

        private final Set<String> known = Set.of("/sites/acme/home", "/sites/acme/news");

        @Test
        void anAnswerWithNoJsonOrBrokenJsonIsRefused() {
            assertThatThrownBy(() -> GeoReport.parse("I cannot help with that.", known))
                    .isInstanceOf(IOException.class).hasMessage("the model did not answer with JSON");
            assertThatThrownBy(() -> GeoReport.parse(null, known))
                    .isInstanceOf(IOException.class).hasMessage("the model did not answer with JSON");
            assertThatThrownBy(() -> GeoReport.parse("{\"summary\": \"cut", known))
                    .isInstanceOf(IOException.class).hasMessage("the model answered with malformed JSON");
        }

        @Test
        void proseAroundTheJsonIsIgnoredAndMissingPartsAreEmpty() throws Exception {
            JSONObject out = GeoReport.parse("Here is the report:\n```json\n{\"summary\":\"  Fine.  \"}\n```\nBye", known);

            assertThat(out.getString("summary")).isEqualTo("Fine.");
            assertThat(out.getString("verdict")).isEqualTo("partial");
            assertThat(out.getJSONArray("compliance").length()).isZero();
            assertThat(out.getJSONArray("priorities").length()).isZero();
            assertThat(out.getJSONArray("quickWins").length()).isZero();
            JSONObject roadmap = out.getJSONObject("roadmap");
            assertThat(roadmap.keySet()).containsExactlyInAnyOrder("now", "next", "later");
            assertThat(roadmap.getJSONArray("now").length()).isZero();
        }

        @Test
        void wordsOutsideTheVocabulariesFallBackAndSpellingsAreFolded() throws Exception {
            JSONObject in = new JSONObject()
                    .put("verdict", " Not-Compliant ")
                    .put("compliance", new JSONArray()
                            .put(new JSONObject().put("area", "Site-Files").put("status", "MET").put("note", "ok"))
                            .put(new JSONObject().put("area", "site_files").put("status", "missing"))
                            .put(new JSONObject().put("area", "weather").put("status", "met"))
                            .put("not an object")
                            .put(new JSONObject().put("area", "links").put("status", "great")))
                    .put("priorities", new JSONArray()
                            .put(new JSONObject().put("title", "Open the members area").put("severity", "Critical")
                                    .put("area", "reachability").put("owner", "administrator").put("effort", "HIGH")
                                    .put("why", "w").put("how", "h")
                                    .put("pages", new JSONArray().put("/sites/acme/home").put("/made/up")
                                            .put(" /sites/acme/news ")))
                            .put(new JSONObject().put("title", "Open the members area").put("area", "reachability"))
                            .put(new JSONObject().put("title", "  "))
                            .put(new JSONObject().put("title", "Write more").put("severity", "urgent")
                                    .put("area", "marketing").put("owner", "ceo").put("effort", "tiny")));

            JSONObject out = GeoReport.parse(in.toString(), known);

            assertThat(out.getString("verdict")).isEqualTo("not_compliant");
            JSONArray compliance = out.getJSONArray("compliance");
            // One row per known area: the second site_files and the unknown area are dropped.
            assertThat(compliance.length()).isEqualTo(2);
            assertThat(compliance.getJSONObject(0).getString("area")).isEqualTo("site_files");
            assertThat(compliance.getJSONObject(0).getString("status")).isEqualTo("met");
            assertThat(compliance.getJSONObject(1).getString("status")).isEqualTo("partial");
            assertThat(compliance.getJSONObject(1).getString("note")).isEmpty();

            JSONArray priorities = out.getJSONArray("priorities");
            assertThat(priorities.length()).isEqualTo(2);
            JSONObject first = priorities.getJSONObject(0);
            assertThat(first.getString("severity")).isEqualTo("critical");
            assertThat(first.getString("effort")).isEqualTo("high");
            assertThat(first.getString("owner")).isEqualTo("administrator");
            assertThat(first.getJSONArray("pages").toList()).containsExactly("/sites/acme/home", "/sites/acme/news");
            JSONObject second = priorities.getJSONObject(1);
            assertThat(second.getString("severity")).isEqualTo("advisory");
            assertThat(second.getString("area")).isEqualTo("content");
            assertThat(second.getString("owner")).isEqualTo("editor");
            assertThat(second.getString("effort")).isEqualTo("medium");
            assertThat(second.getJSONArray("pages").length()).isZero();
        }

        @Test
        void everyListAndTextIsBounded() throws Exception {
            JSONArray priorities = new JSONArray();
            JSONArray wins = new JSONArray().put("").put("  ");
            JSONArray pages = new JSONArray();
            for (int i = 0; i < 20; i++) {
                priorities.put(new JSONObject().put("title", "Fix " + i));
                wins.put("win " + i);
                pages.put("/sites/acme/home");
            }
            priorities.put(0, new JSONObject().put("title", "x".repeat(300)).put("pages", pages));
            JSONObject in = new JSONObject().put("summary", "s".repeat(2000)).put("priorities", priorities)
                    .put("quickWins", wins).put("roadmap", new JSONObject().put("now", wins).put("later", "not a list"));

            JSONObject out = GeoReport.parse(in.toString(), known);

            assertThat(out.getString("summary")).hasSize(1600).endsWith("…");
            assertThat(out.getJSONArray("priorities").length()).isEqualTo(15);
            assertThat(out.getJSONArray("priorities").getJSONObject(0).getString("title")).hasSize(200).endsWith("…");
            assertThat(out.getJSONArray("priorities").getJSONObject(0).getJSONArray("pages").length()).isEqualTo(8);
            assertThat(out.getJSONArray("quickWins").length()).isEqualTo(8);
            assertThat(out.getJSONArray("quickWins").getString(0)).isEqualTo("win 0");
            assertThat(out.getJSONObject("roadmap").getJSONArray("now").length()).isEqualTo(8);
            assertThat(out.getJSONObject("roadmap").getJSONArray("later").length()).isZero();
        }

        @Test
        void thePagesOfThePrioritiesAreThoseTheDigestListed() throws Exception {
            String answer = "{\"priorities\":[{\"title\":\"Fix\",\"pages\":[\"/sites/acme/home/p1\",\"/sites/acme/home/p40\"]}]}";
            GeoReportWriter writer = mock(GeoReportWriter.class);
            when(writer.write(anyString(), anyString()))
                    .thenReturn(new GeoReportWriter.Answer(answer, false, "p", "m", 1, 1, null));
            JSONArray failures = new JSONArray();
            for (int i = 0; i < 2; i++) {
                failures.put(new JSONObject().put("path", "/sites/acme/home/p" + i));
            }
            JSONObject report;
            try (MockedStatic<ScanStore> store = mockStatic(ScanStore.class);
                 MockedStatic<Languages> languages = mockStatic(Languages.class);
                 MockedStatic<StructuredData> schema = mockStatic(StructuredData.class)) {
                stubMeasurements(store, languages, schema);
                store.when(() -> ScanStore.read("/sites/acme", "en")).thenReturn(new JSONObject().put("run",
                        new JSONObject().put("aggregate", new JSONObject()).put("failures", failures)));
                report = GeoReport.generate("/sites/acme", "en", "en", "https://acme.example", writer);
            }

            assertThat(report.getJSONArray("priorities").getJSONObject(0).getJSONArray("pages").toList())
                    .containsExactly("/sites/acme/home/p1");
            assertThat(report.getJSONObject("usage").has("cost")).as("no cost given, none shown").isFalse();
            assertThat(report.getBoolean("truncated")).isFalse();
        }
    }
}
