package io.github.kinkywonder.animebase;

final class CatalogFilters {
    private CatalogFilters() {}

    static int year(String value) {
        if (value==null||!value.matches("[0-9]{4}")) return 0;
        int n=Integer.parseInt(value);
        return n>=1907&&n<=2199?n:0;
    }

    static boolean older(String value,int minYear) {
        int n=year(value);
        return n!=0&&n<minYear;
    }

    static boolean accepts(String kind,String year,boolean hideOna,int minYear) {
        return !(hideOna&&"ona".equalsIgnoreCase(kind))&&!older(year,minYear);
    }
}
