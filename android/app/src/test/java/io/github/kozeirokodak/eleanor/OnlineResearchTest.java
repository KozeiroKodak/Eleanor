package io.github.kozeirokodak.eleanor;
import org.json.*;
import org.junit.Test;
import static org.junit.Assert.*;
public class OnlineResearchTest{
 @Test public void rejectsUngrounded()throws Exception{assertFalse(OnlineResearch.parseGemini(new JSONObject("{\"candidates\":[{\"content\":{\"parts\":[{\"text\":\"fake\"}]}}]}")).ok);assertFalse(OnlineResearch.parseDuck(new JSONObject("{\"AbstractText\":\"text\"}")).ok);}
 @Test public void duckWithSource()throws Exception{assertTrue(OnlineResearch.parseDuck(new JSONObject("{\"AbstractText\":\"text\",\"AbstractURL\":\"https://example.org/\"}")).ok);}
 @Test public void wikiSource()throws Exception{JSONObject page=new JSONObject().put("title","Fotossíntese").put("extract","Texto informativo com pelo menos sessenta caracteres sobre a fotossíntese, para teste.").put("fullurl","https://pt.wikipedia.org/wiki/Fotoss%C3%ADntese");JSONObject d=new JSONObject().put("query",new JSONObject().put("pages",new JSONArray().put(page)));assertTrue(OnlineResearch.parseWiki(d,"fotossíntese").ok);}
 @Test public void tomorrowIndex()throws Exception{JSONObject d=new JSONObject("{\"daily\":{\"time\":[\"2026-12-02\",\"2026-12-03\"],\"temperature_2m_min\":[10,11],\"temperature_2m_max\":[20,21],\"precipitation_probability_max\":[30,40]}}");assertTrue(OnlineResearch.parseMeteo(d,"Local",true,true,"https://open-meteo.com").text.contains("2026-12-03"));}
}
