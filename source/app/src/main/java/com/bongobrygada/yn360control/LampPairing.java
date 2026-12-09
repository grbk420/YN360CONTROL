package com.bongobrygada.yn360control;
final class LampPairing {
    static boolean same(String a,String b){return a!=null&&b!=null&&a.equalsIgnoreCase(b);}
    static boolean conflicts(String candidate,String otherSaved,String otherConnected){
        return same(candidate,otherSaved)||same(candidate,otherConnected);
    }
    static boolean likely(String name,boolean advertised){
        if(advertised)return true;
        if(name==null)return false;
        String n=name.toUpperCase(java.util.Locale.ROOT).replaceAll("[^A-Z0-9]","");
        return n.contains("YN360")||n.contains("YONGNUO")||n.startsWith("YNLED");
    }
}
