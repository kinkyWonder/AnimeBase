package io.github.kinkywonder.animebase;

import java.net.URL;

public final class AniBasePosterTest {
    private static void check(boolean yes) {
        if(!yes)throw new AssertionError("Poster policy test failed");
    }
    public static void main(String[] args)throws Exception {
        String cover="https://cdn.myanimelist.net/images/anime/4/19644.jpg";
        String canonical="<meta content='https://myanimelist.net/anime/1/Cowboy_Bebop' property='og:url'>";
        String poster="<meta property=\"og:image\" content=\""+cover+"\">";
        check(cover.equals(Provider.malArtwork(canonical+poster,"1")));
        check(Provider.malArtwork(canonical+poster,"2")==null);
        check(Provider.malArtwork(canonical+poster.replace("cdn.myanimelist.net","cdn.myanimelist.net.evil.example"),"1")==null);
        check(Provider.malArtwork(canonical+poster.replace("/images/anime/4/19644.jpg","/img/questionmark.png"),"1")==null);
        check(Provider.malArtwork(canonical+poster.replace("https:","http:"),"1")==null);
        check(Provider.malArtwork(poster,"1")==null);
        check(Provider.malArtwork(canonical.replace("myanimelist.net","example.com")+poster,"1")==null);
        check(Provider.allowed(new URL(cover),true));
        check(!Provider.allowed(new URL(cover),false));
        check(Provider.allowed(new URL("https://shikimori.io/uploads/poster/animes/1/main-abcd.webp"),true));
        check(!Provider.allowed(new URL("https://shikimori.io/assets/globals/missing/original.png"),true));
        System.out.println("AniBase poster validated identity and URL policy");
    }
}
