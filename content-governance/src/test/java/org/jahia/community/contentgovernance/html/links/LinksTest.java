/*
 * Copyright (C) 2026 - present Jahia Solutions Group SA. Licensed under the MIT License.
 */
package org.jahia.community.contentgovernance.html.links;

import org.jahia.services.content.JCRCallback;
import org.jahia.services.content.JCRSessionWrapper;
import org.jahia.services.content.JCRTemplate;
import org.jahia.services.usermanager.JahiaUser;
import org.jsoup.Jsoup;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import javax.jcr.RepositoryException;
import java.io.IOException;
import java.io.InputStream;
import java.net.InetAddress;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class LinksTest {

    private static final Duration TIMEOUT = Duration.ofSeconds(1);

    @Test
    void sortsInternalAndExternalLinks() {
        String html = "<a href='/cms/render/live/en/sites/digitall/home/about.html'>a</a>"
                + "<a href='/en/sites/digitall/home/caf%C3%A9.html?x=1#top'>b</a>"
                + "<a href='https://www.example.com/blog'>c</a><a href='http://localhost:8230/sites/digitall/home.html'>d</a>"
                + "<a href='/vanity-url'>e</a><a href='#top'>f</a><a href='mailto:a@b.c'>g</a>"
                + "<a href='ftp://files.example.com/x'>h</a>";
        LinkExtractor.Links links = LinkExtractor.extract(Jsoup.parse(html), Set.of("localhost"));
        assertEquals(List.of("/sites/digitall/home/about", "/sites/digitall/home/café", "/sites/digitall/home"),
                List.copyOf(links.internalPaths));
        assertEquals(List.of("https://www.example.com/blog"), List.copyOf(links.externalUrls));
        assertEquals(1, links.unresolved);
    }

    @Test
    void readsALinkToAServerNameOfTheSiteAsInternal() {
        String html = "<a href='https://www.digitall.example/cms/render/default/en/sites/digitall/home.html'>a</a>";
        LinkExtractor.Links links = LinkExtractor.extract(Jsoup.parse(html), Set.of("www.digitall.example"));
        assertEquals(List.of("/sites/digitall/home"), List.copyOf(links.internalPaths));
        assertTrue(links.externalUrls.isEmpty());
    }

    @Test
    void refusesEveryPrivateAddress() throws Exception {
        for (String address : new String[]{"127.0.0.1", "10.1.2.3", "172.16.0.1", "192.168.1.1", "169.254.169.254",
                "100.64.0.1", "0.0.0.0", "192.0.0.8", "::1", "fd00::1", "fe80::1", "224.0.0.1", "::ffff:10.0.0.1"}) {
            assertFalse(ExternalLinkChecker.isPublicAddress(InetAddress.getByName(address)), address);
        }
        assertTrue(ExternalLinkChecker.isPublicAddress(InetAddress.getByName("93.184.216.34")));
    }

    @Test
    void blocksAPrivateHostAndAnotherScheme() {
        assertEquals(ExternalLinkChecker.BLOCKED,
                ExternalLinkChecker.checkOne(null, "http://127.0.0.1:8080/admin", TIMEOUT).state());
        assertEquals(ExternalLinkChecker.BLOCKED,
                ExternalLinkChecker.checkOne(null, "http://localhost/", TIMEOUT).state());
        assertEquals(ExternalLinkChecker.BLOCKED,
                ExternalLinkChecker.checkOne(null, "http://192.168.10.10/admin", TIMEOUT).state());
        assertEquals(ExternalLinkChecker.BLOCKED,
                ExternalLinkChecker.checkOne(null, "http://[::1]:8080/", TIMEOUT).state());
        assertEquals(ExternalLinkChecker.BLOCKED,
                ExternalLinkChecker.checkOne(null, "file:///etc/passwd", TIMEOUT).state());
    }

    @Test
    void readsAStatus() {
        assertEquals(ExternalLinkChecker.BROKEN, ExternalLinkChecker.stateOf(404));
        assertEquals(ExternalLinkChecker.BROKEN, ExternalLinkChecker.stateOf(410));
        assertEquals(ExternalLinkChecker.NOT_VERIFIED, ExternalLinkChecker.stateOf(403));
        assertEquals(ExternalLinkChecker.OK, ExternalLinkChecker.stateOf(301));
        assertEquals(ExternalLinkChecker.UNREACHABLE, ExternalLinkChecker.stateOf(503));
    }

    @Test
    void checksNoExternalLinkOfAPrivateAddress() {
        String html = "<a href='http://10.0.0.5/admin'>a</a><a href='http://169.254.169.254/latest/meta-data'>b</a>";
        LinkCheck.ExternalLinks links = LinkCheck.external(Jsoup.parse(html), Set.of("localhost"));
        assertEquals(2, links.found());
        assertEquals(List.of("http://10.0.0.5/admin", "http://169.254.169.254/latest/meta-data"), links.blocked());
        assertEquals(0, links.ok());
    }

    /** A public address written as a literal, so that the guard resolves no name. */
    private static final String PUBLIC = "http://93.184.216.34/page";

    /** A client that answers each request with the next status, and records the requests it got. */
    @SuppressWarnings("unchecked")
    private static HttpClient answering(List<HttpRequest> requests, InputStream body, int... statuses) throws Exception {
        HttpClient client = mock(HttpClient.class);
        int[] next = {0};
        when(client.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class))).thenAnswer(call -> {
            requests.add(call.getArgument(0));
            HttpResponse<InputStream> response = mock(HttpResponse.class);
            when(response.statusCode()).thenReturn(statuses[next[0]++]);
            when(response.body()).thenReturn(body);
            return response;
        });
        return client;
    }

    @Test
    void refusesTheEdgesOfThePrivateRanges_andAcceptsTheAddressesBesideThem() throws Exception {
        // Carrier-grade NAT is 100.64.0.0/10, 192.0.0.0/24 is reserved, 172.16.0.0/12 is private
        for (String address : new String[]{"100.64.0.0", "100.127.255.255", "192.0.0.0", "192.0.0.255", "0.1.2.3",
                "172.31.255.255", "10.255.255.255", "127.255.255.254", "fc00::1", "fdff:ffff::1", "fec0::1", "ff02::1",
                "::", "169.254.0.1"}) {
            assertFalse(ExternalLinkChecker.isPublicAddress(InetAddress.getByName(address)), address);
        }
        for (String address : new String[]{"100.63.255.255", "100.128.0.0", "192.0.1.1", "192.1.0.0", "172.32.0.1", "11.0.0.1",
                "2606:4700:4700::1111", "fbff::1"}) {
            assertTrue(ExternalLinkChecker.isPublicAddress(InetAddress.getByName(address)), address);
        }
    }

    @Test
    void blocksAHostThatDoesNotResolve_andALinkWithNoHostOrAnotherScheme() {
        assertFalse(ExternalLinkChecker.isPublicHost("unknown-host.invalid"));
        assertEquals(ExternalLinkChecker.BLOCKED,
                ExternalLinkChecker.checkOne(null, "http://unknown-host.invalid/", TIMEOUT).state());
        assertEquals(ExternalLinkChecker.BLOCKED, ExternalLinkChecker.checkOne(null, "http:///etc/passwd", TIMEOUT).state());
        assertEquals(ExternalLinkChecker.BLOCKED, ExternalLinkChecker.checkOne(null, "javascript:alert(1)", TIMEOUT).state());
        assertEquals(ExternalLinkChecker.BLOCKED, ExternalLinkChecker.checkOne(null, "gopher://93.184.216.34/", TIMEOUT).state());
        assertEquals(ExternalLinkChecker.BLOCKED, ExternalLinkChecker.checkOne(null, "/relative/path", TIMEOUT).state());
        // https is guarded as http is
        assertEquals(ExternalLinkChecker.BLOCKED, ExternalLinkChecker.checkOne(null, "https://10.0.0.1/", TIMEOUT).state());
        assertEquals(ExternalLinkChecker.BLOCKED,
                ExternalLinkChecker.checkOne(null, "https://169.254.169.254/latest", TIMEOUT).state());
    }

    @Test
    void reportsALinkThatIsNoAddressAsBroken_withoutCallingIt() {
        ExternalLinkChecker.Result result = ExternalLinkChecker.checkOne(null, "http://www.example.com/a b", TIMEOUT);

        assertEquals(new ExternalLinkChecker.Result("http://www.example.com/a b", ExternalLinkChecker.BROKEN, 0), result);
    }

    @Test
    void sendsAHeadRequestWithItsUserAgent_andClosesTheBodyAtOnce() throws Exception {
        List<HttpRequest> requests = new ArrayList<>();
        InputStream body = mock(InputStream.class);
        HttpClient client = answering(requests, body, 200);

        ExternalLinkChecker.Result result = ExternalLinkChecker.checkOne(client, "HTTP://93.184.216.34/page", TIMEOUT);

        // The scheme is read in any case
        assertEquals(new ExternalLinkChecker.Result("HTTP://93.184.216.34/page", ExternalLinkChecker.OK, 200), result);
        assertEquals(1, requests.size());
        assertEquals("HEAD", requests.get(0).method());
        assertEquals(TIMEOUT, requests.get(0).timeout().orElseThrow());
        assertEquals(List.of("Jahia-Content-Governance-LinkCheck"), requests.get(0).headers().allValues("User-Agent"));
        // Only the status counts: a large or endless body is never read
        verify(body).close();
    }

    @Test
    void sendsAGetWhenTheServerRefusesHead() throws Exception {
        for (int refusal : new int[]{405, 501}) {
            List<HttpRequest> requests = new ArrayList<>();
            HttpClient client = answering(requests, InputStream.nullInputStream(), refusal, 404);

            ExternalLinkChecker.Result result = ExternalLinkChecker.checkOne(client, PUBLIC, TIMEOUT);

            assertEquals(new ExternalLinkChecker.Result(PUBLIC, ExternalLinkChecker.BROKEN, 404), result);
            assertEquals(List.of("HEAD", "GET"), requests.stream().map(HttpRequest::method).toList());
        }
    }

    @Test
    void followsNoRedirect_aRedirectCountsAsAnAnswer() throws Exception {
        List<HttpRequest> requests = new ArrayList<>();
        HttpClient client = answering(requests, InputStream.nullInputStream(), 302);

        assertEquals(new ExternalLinkChecker.Result(PUBLIC, ExternalLinkChecker.OK, 302),
                ExternalLinkChecker.checkOne(client, PUBLIC, TIMEOUT));
        assertEquals(1, requests.size());
    }

    @Test
    @SuppressWarnings("unchecked")
    void reportsALinkWithNoAnswerAsUnreachable() throws Exception {
        HttpClient failing = mock(HttpClient.class);
        when(failing.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class))).thenThrow(new IOException("timeout"));
        assertEquals(new ExternalLinkChecker.Result(PUBLIC, ExternalLinkChecker.UNREACHABLE, 0),
                ExternalLinkChecker.checkOne(failing, PUBLIC, TIMEOUT));

        HttpClient refusing = mock(HttpClient.class);
        when(refusing.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class)))
                .thenThrow(new IllegalArgumentException("restricted header"));
        assertEquals(ExternalLinkChecker.UNREACHABLE, ExternalLinkChecker.checkOne(refusing, PUBLIC, TIMEOUT).state());
    }

    @Test
    @SuppressWarnings("unchecked")
    void keepsTheInterruptionOfTheThread() throws Exception {
        HttpClient interrupted = mock(HttpClient.class);
        when(interrupted.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class)))
                .thenThrow(new InterruptedException());
        try {
            assertEquals(ExternalLinkChecker.UNREACHABLE, ExternalLinkChecker.checkOne(interrupted, PUBLIC, TIMEOUT).state());
            assertTrue(Thread.currentThread().isInterrupted());
        } finally {
            Thread.interrupted();
        }
    }

    @Test
    void readsEveryStatusThatProvesNothing() {
        for (int status : new int[]{401, 403, 429}) {
            assertEquals(ExternalLinkChecker.NOT_VERIFIED, ExternalLinkChecker.stateOf(status), String.valueOf(status));
        }
        for (int status : new int[]{500, 502, 504, 599}) {
            assertEquals(ExternalLinkChecker.UNREACHABLE, ExternalLinkChecker.stateOf(status), String.valueOf(status));
        }
        for (int status : new int[]{200, 204, 302, 304}) {
            assertEquals(ExternalLinkChecker.OK, ExternalLinkChecker.stateOf(status), String.valueOf(status));
        }
    }

    @Test
    void checksEachLinkAndKeepsTheirOrder() {
        List<ExternalLinkChecker.Result> results = ExternalLinkChecker.check(
                List.of("http://10.0.0.1/", "not an address", "ftp://93.184.216.34/", "http://[::1]/"), TIMEOUT);

        assertEquals(List.of("http://10.0.0.1/", "not an address", "ftp://93.184.216.34/", "http://[::1]/"),
                results.stream().map(ExternalLinkChecker.Result::url).toList());
        assertEquals(List.of(ExternalLinkChecker.BLOCKED, ExternalLinkChecker.BROKEN, ExternalLinkChecker.BLOCKED,
                ExternalLinkChecker.BLOCKED), results.stream().map(ExternalLinkChecker.Result::state).toList());
    }

    @Test
    void checksTheFirstHundredExternalLinksOnly() {
        String html = IntStream.range(0, LinkCheck.MAX_EXTERNAL_LINKS + 3)
                .mapToObj(i -> "<a href='http://10.0.0." + (i % 250) + "/p" + i + "'>x</a>").collect(Collectors.joining());

        LinkCheck.ExternalLinks links = LinkCheck.external(Jsoup.parse(html), Set.of("localhost"));

        assertEquals(LinkCheck.MAX_EXTERNAL_LINKS + 3, links.found());
        assertEquals(3, links.skippedAboveLimit());
        assertEquals(LinkCheck.MAX_EXTERNAL_LINKS, links.blocked().size());
        assertEquals("http://10.0.0.0/p0", links.blocked().get(0));
        assertTrue(links.broken().isEmpty() && links.notVerified().isEmpty() && links.unreachable().isEmpty());
    }

    @Test
    void anInternalLinkIsBrokenWhenItsNodeIsMissingOrNotPublished() throws RepositoryException {
        JahiaUser editor = mock(JahiaUser.class);
        JCRSessionWrapper edit = mock(JCRSessionWrapper.class);
        when(edit.getUser()).thenReturn(editor);
        when(edit.getLocale()).thenReturn(Locale.FRENCH);
        when(edit.nodeExists("/sites/digitall/home/about")).thenReturn(true);
        when(edit.nodeExists("/sites/digitall/home/draft")).thenReturn(true);
        when(edit.nodeExists("/sites/digitall/home/a:b:c")).thenThrow(new IllegalArgumentException("not a path"));
        JCRSessionWrapper live = mock(JCRSessionWrapper.class);
        when(live.nodeExists("/sites/digitall/home/about")).thenReturn(true);
        when(live.nodeExists("/sites/digitall/home/a:b:c")).thenThrow(new RepositoryException("not a path"));
        JCRTemplate template = mock(JCRTemplate.class);
        when(template.doExecute(eq(editor), eq("live"), eq(Locale.FRENCH), any()))
                .thenAnswer(call -> call.<JCRCallback<?>>getArgument(3).doInJCR(live));
        String html = "<a href='/cms/render/live/fr/sites/digitall/home/about.html'>a</a>"
                + "<a href='/fr/sites/digitall/home/draft.html'>b</a><a href='/sites/digitall/home/gone.html'>c</a>"
                + "<a href='/sites/digitall/home/a:b:c.html'>d</a><a href='/promo'>e</a>";

        LinkCheck.InternalLinks links;
        try (MockedStatic<JCRTemplate> templates = mockStatic(JCRTemplate.class)) {
            templates.when(JCRTemplate::getInstance).thenReturn(template);
            links = LinkCheck.internal(Jsoup.parse(html), Set.of("localhost"), edit);
        }

        // The live workspace is read as the editor, in the language of the check: what a visitor of the language opens
        verify(template).doExecute(eq(editor), eq("live"), eq(Locale.FRENCH), any());
        assertEquals(4, links.checked());
        assertEquals(1, links.notCheckedVanityLinks());
        assertEquals(List.of(new LinkCheck.BrokenPath("/sites/digitall/home/draft", "not_published"),
                new LinkCheck.BrokenPath("/sites/digitall/home/gone", "missing"),
                new LinkCheck.BrokenPath("/sites/digitall/home/a:b:c", "missing")), links.broken());
    }

    @Test
    void anExternalLinkIsNeverCheckedAsInternal() throws RepositoryException {
        JCRSessionWrapper edit = mock(JCRSessionWrapper.class);
        JCRTemplate template = mock(JCRTemplate.class);
        when(template.doExecute(any(), eq("live"), any(), any())).thenReturn(Set.of());

        LinkCheck.InternalLinks links;
        try (MockedStatic<JCRTemplate> templates = mockStatic(JCRTemplate.class)) {
            templates.when(JCRTemplate::getInstance).thenReturn(template);
            links = LinkCheck.internal(Jsoup.parse("<a href='https://www.example.com/sites/x'>a</a>"), Set.of("localhost"),
                    edit);
        }

        assertEquals(new LinkCheck.InternalLinks(0, 0, List.of()), links);
        verify(edit, org.mockito.Mockito.never()).nodeExists(any());
    }
}
