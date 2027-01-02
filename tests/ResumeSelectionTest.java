package dev.sovo.player;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public final class ResumeSelectionTest {
    static class Book {
        final String id;
        final long last;
        Book(String id, long last) { this.id = id; this.last = last; }
    }
    private static void check(boolean result, String name) {
        if (!result) throw new AssertionError(name);
    }
    static Book latest(List<Book> books) { return ResumeSelection.latest(books, b -> b.last); }
    public static void main(String[] args) {
        Book imported = new Book("import-only", 0), older = new Book("older", 10);
        Book recent = new Book("recent", 100), invalid = new Book("invalid", -1);
        check(latest(Collections.emptyList()) == null, "empty library");
        check(latest(Arrays.asList(imported, invalid)) == null, "no listening history");
        check(latest(Arrays.asList(older, imported, recent)) == recent, "select newest, not first");
        check(latest(Arrays.asList(recent, older, imported)) == recent, "independent input order");
        check(latest(Arrays.asList(older, imported)) == older, "removed recent falls back");
        check(latest(Arrays.asList(imported)) == null, "removed final listened book");
        check(latest(Arrays.asList(recent, new Book("tie", 100))) == recent, "stable timestamp tie");
        check(ResumeSelection.shouldResume(recent), "history provides resume");
        check(!ResumeSelection.shouldResume(null), "no history opens library");
        System.out.println("ResumeSelection: 9 checks passed");
    }
}
