package com.finsight.service;

import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import java.nio.charset.StandardCharsets;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

@Component
public class AiServiceClient {
    private final String serviceKey;
    private final ObjectMapper mapper;
    private final String baseUrl;
    private final HttpClient httpClient = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build();
    public AiServiceClient(ObjectMapper mapper,@Value("${finsight.ai.base-url}") String baseUrl,@Value("${finsight.ai.service-key}") String serviceKey){this.mapper=mapper;this.baseUrl=baseUrl;this.serviceKey=serviceKey;}
    @SuppressWarnings("unchecked")
    public Map<String,Object> parseStatement(byte[] bytes,String filename,String password){
        String boundary="FinSightBoundary"+java.util.UUID.randomUUID().toString().replace("-","");
        String safeFilename=filename==null?"statement":filename.replaceAll("[^A-Za-z0-9._-]","_");
        try {
            ByteArrayOutputStream body=new ByteArrayOutputStream();
            write(body,"--"+boundary+"\r\nContent-Disposition: form-data; name=\"file\"; filename=\""+safeFilename+"\"\r\nContent-Type: application/octet-stream\r\n\r\n");
            body.write(bytes);
            write(body,"\r\n");
            if(password!=null&&!password.isBlank()){
                write(body,"--"+boundary+"\r\nContent-Disposition: form-data; name=\"password\"\r\nContent-Type: text/plain; charset=UTF-8\r\n\r\n"+password+"\r\n");
            }
            write(body,"--"+boundary+"--\r\n");
            var request=HttpRequest.newBuilder(URI.create(baseUrl+"/v1/statements/parse"))
                .header("X-Internal-Service-Key",serviceKey)
                .header("Content-Type","multipart/form-data; boundary="+boundary)
                .POST(HttpRequest.BodyPublishers.ofByteArray(body.toByteArray())).build();
            var response=httpClient.send(request,HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if(response.statusCode()<200||response.statusCode()>=300)throw new IllegalStateException("AI service returned HTTP "+response.statusCode()+".");
            return mapper.readValue(response.body(),new TypeReference<Map<String,Object>>(){});
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("AI service request was interrupted.",exception);
        } catch (IOException exception) {
            throw new IllegalStateException("AI service request failed.",exception);
        }
    }
    private void write(ByteArrayOutputStream output,String value)throws IOException{output.write(value.getBytes(StandardCharsets.UTF_8));}
    @SuppressWarnings("unchecked")
    public Map<String,Object> respond(Map<String,Object> request){return postJson("/v1/assistant/respond",request);}
    @SuppressWarnings("unchecked")
    public Map<String,Object> forecast(Map<String,Object> request){return postJson("/v1/forecast",request);}
    @SuppressWarnings("unchecked")
    public Map<String,Object> recurring(Map<String,Object> request){return postJson("/v1/recurring",request);}
    @SuppressWarnings("unchecked")
    public Map<String,Object> anomalies(Map<String,Object> request){return postJson("/v1/anomalies",request);}
    @SuppressWarnings("unchecked")
    private Map<String,Object> postJson(String path,Map<String,Object> request){
        try {
            byte[] json=mapper.writeValueAsString(request).getBytes(StandardCharsets.UTF_8);
            var outbound=HttpRequest.newBuilder(URI.create(baseUrl+path))
                .header("X-Internal-Service-Key",serviceKey)
                .header("Content-Type",MediaType.APPLICATION_JSON_VALUE)
                .POST(HttpRequest.BodyPublishers.ofByteArray(json)).build();
            var response=httpClient.send(outbound,HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if(response.statusCode()<200||response.statusCode()>=300)throw new IllegalStateException("AI service returned HTTP "+response.statusCode()+".");
            return mapper.readValue(response.body(),new TypeReference<Map<String,Object>>(){});
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("AI service request was interrupted.",exception);
        } catch (Exception exception) {
            if(exception instanceof IllegalStateException stateException)throw stateException;
            throw new IllegalStateException("AI service request failed.",exception);
        }
    }
}
