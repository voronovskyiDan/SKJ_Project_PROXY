package Data;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public class BiMap  {
    private final ConcurrentHashMap<String, Vertex> keyToVertex = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<Vertex, String> vertexToKey = new ConcurrentHashMap<>();

    public Vertex getRoute(String key){
        return keyToVertex.get(key);
    }
    public String getRoute(Vertex vertex){
        return vertexToKey.get(vertex);
    }

    public void putRoute(String key, Vertex vertex){
        keyToVertex.put(key, vertex);
        vertexToKey.put(vertex, key);
    }
    public void putRoute(Vertex vertex, String key){
        keyToVertex.put(key, vertex);
        vertexToKey.put(vertex, key);
    }

    public boolean containsVertex(Vertex v){
        return vertexToKey.containsKey(v);
    }
    public boolean containsKey(String key){
        return keyToVertex.containsKey(key);
    }

    public Set<String> keySet(){
        return keyToVertex.keySet();
    }
    public Set<Vertex> vertexSet(){
        return vertexToKey.keySet();
    }

    public void removeVertex(Vertex v){
        String key = vertexToKey.get(v);
        vertexToKey.remove(v);
        keyToVertex.remove(key);
    }
    public void removeKey(String key){
        Vertex v = keyToVertex.get(key);
        vertexToKey.remove(v);
        keyToVertex.remove(key);
    }

    public void clear(){
        keyToVertex.clear();
        vertexToKey.clear();
    }

}
