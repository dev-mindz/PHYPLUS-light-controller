package java.util.concurrent

/** JS is single-threaded: a plain HashMap is enough for the effect tester. */
class ConcurrentHashMap<K, V> : HashMap<K, V>()
