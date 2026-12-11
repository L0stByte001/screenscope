package io.github.l0stbyte001.screenscope;

/** A single short-lived, one-use snapshot. IDs from an older handoff cannot consume a new one. */
final class OneTimeResume<T> {
    private String key;
    private T data;
    private long expires;
    synchronized void put(String id,T value,long until) {
        key=id; data=value; expires=until;
    }
    synchronized T take(String id,long now) {
        if(id==null || !id.equals(key)) return null;
        T result=now<expires?data:null;
        clear(id);
        return result;
    }
    synchronized void clear(String id) {
        if(id!=null && id.equals(key)) {
            key=null; data=null; expires=0;
        }
    }
}
