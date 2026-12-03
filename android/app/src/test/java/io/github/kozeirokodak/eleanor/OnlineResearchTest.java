package io.github.kozeirokodak.eleanor;
import org.json.*;
import org.junit.Test;
import static org.junit.Assert.*;
public class OnlineResearchTest{
 @Test public void generalSeparateFromSearch()throws Exception{
   JSONObject response=new JSONObject().put("answer_kind","general").put("answer","A fotossíntese converte luz em energia química.").put("model","gemini-3.5-flash-lite");
   OnlineResearch.Result good=OnlineResearch.parseGeneral(response);assertTrue(good.ok);assertTrue(good.sources.isEmpty());assertTrue(good.suggestions.isEmpty());
   assertFalse(OnlineResearch.parseGateway(response).ok);
   assertFalse(OnlineResearch.parseGeneral(response.put("sources",new JSONArray().put("https://example.org"))).ok);
 }
 private JSONObject auxiliaryFixture()throws Exception{
   JSONObject e=new JSONObject().put("id",1).put("title","FastAPI docs").put("url","https://fastapi.tiangolo.com/tutorial/response-model/").put("excerpt","A response model validates and serializes output returned by a path operation.");
   return new JSONObject().put("ok",true).put("research_kind","external_web").put("answer","Valida a saída.").put("model","gemini-3.5-flash-lite").put("planner_model","gemini-3.5-flash-lite").put("sources",new JSONArray().put(e.getString("url"))).put("evidence",new JSONArray().put(e));
 }
 @Test public void auxiliaryEvidenceIsSeparateAndBounded()throws Exception{
   OnlineResearch.Result r=OnlineResearch.parseAuxiliary(auxiliaryFixture());
   assertTrue(r.ok);assertEquals(1,r.evidence.size());assertTrue(r.suggestions.isEmpty());
   String input=OnlineResearch.localInput("Para que serve response_model?",r,512);
   assertTrue(input.contains("response_model"));assertTrue(input.contains("validates and serializes"));assertTrue(input.getBytes(java.nio.charset.StandardCharsets.UTF_8).length<=480);
   assertFalse(OnlineResearch.parseGateway(auxiliaryFixture()).ok);
   assertFalse(OnlineResearch.parseAuxiliary(auxiliaryFixture().put("sources",new JSONArray().put("https://example.org/"))).ok);
   assertFalse(OnlineResearch.parseAuxiliary(auxiliaryFixture().put("evidence",new JSONArray())).ok);
   assertFalse(OnlineResearch.parseAuxiliary(auxiliaryFixture().put("suggestions","<script>")).ok);
 }
 @Test public void timingIsOptionalAndBounded()throws Exception{
   JSONObject timing=new JSONObject().put("plan_ms",0).put("search_ms",710).put("review_ms",450).put("total_ms",1160).put("auth_ms",100).put("plan_skipped",true);
   OnlineResearch.Result r=OnlineResearch.parseAuxiliary(auxiliaryFixture().put("timing",timing));assertTrue(r.ok);assertTrue(r.timing.contains("Busca: 710 ms"));assertTrue(r.timing.contains("Plano direto"));
   assertTrue(OnlineResearch.parseAuxiliary(auxiliaryFixture()).timing.isEmpty());
 }
 @Test public void multiProviderContract()throws Exception{
   JSONObject j=auxiliaryFixture().put("search_provider","you").put("model","groq:openai/gpt-oss-20b").put("planner_model","local-query");
   OnlineResearch.Result r=OnlineResearch.parseAuxiliary(j);assertTrue(r.ok);assertTrue(r.provider.contains("You.com"));assertTrue(r.text.contains("groq:"));
   assertTrue(OnlineResearch.parseAuxiliary(j.put("model","local-evidence")).ok);
   assertFalse(OnlineResearch.parseAuxiliary(j.put("search_provider","https://arbitrary.example")).ok);
   assertFalse(OnlineResearch.parseAuxiliary(auxiliaryFixture().put("model","unknown:model")).ok);
 }
 @Test public void rejectsUngrounded()throws Exception{assertFalse(OnlineResearch.parseGemini(new JSONObject("{\"candidates\":[{\"content\":{\"parts\":[{\"text\":\"fake\"}]}}]}")).ok);assertFalse(OnlineResearch.parseDuck(new JSONObject("{\"AbstractText\":\"text\"}")).ok);}
 @Test public void groundedGemini()throws Exception{
  JSONObject web=new JSONObject().put("uri","https://example.org/source");
  JSONObject meta=new JSONObject().put("groundingChunks",new JSONArray().put(new JSONObject().put("web",web))).put("groundingSupports",new JSONArray().put(new JSONObject().put("groundingChunkIndices",new JSONArray().put(0)))).put("searchEntryPoint",new JSONObject().put("renderedContent","<div>Search suggestions</div>"));
  JSONObject content=new JSONObject().put("parts",new JSONArray().put(new JSONObject().put("text","Resultado")));
  JSONObject candidate=new JSONObject().put("content",content).put("groundingMetadata",meta);
  OnlineResearch.Result result=OnlineResearch.parseGemini(new JSONObject().put("candidates",new JSONArray().put(candidate)));
  assertTrue(result.ok);assertTrue(result.sources.contains("https://example.org/source"));assertFalse(result.suggestions.isEmpty());
 }
 @Test public void gatewayRequiresEvidence()throws Exception{
   assertFalse(OnlineResearch.parseGateway(new JSONObject().put("answer","fake")).ok);
   JSONObject good=new JSONObject().put("answer","Resposta").put("sources",new JSONArray().put("https://example.org/source")).put("model","gemini-3.8-flash").put("suggestions","<div>Search</div>");
   assertTrue(OnlineResearch.parseGateway(good).ok);
   assertFalse(OnlineResearch.parseGateway(good.put("sources",new JSONArray().put("javascript:alert(1)"))).ok);
 }
 @Test public void duckWithSource()throws Exception{assertTrue(OnlineResearch.parseDuck(new JSONObject("{\"AbstractText\":\"text\",\"AbstractURL\":\"https://example.org/\"}")).ok);}
 @Test public void wikiSource()throws Exception{JSONObject page=new JSONObject().put("title","Fotossíntese").put("extract","Texto informativo com pelo menos sessenta caracteres sobre a fotossíntese, para teste.").put("fullurl","https://pt.wikipedia.org/wiki/Fotoss%C3%ADntese");JSONObject d=new JSONObject().put("query",new JSONObject().put("pages",new JSONArray().put(page)));assertTrue(OnlineResearch.parseWiki(d,"fotossíntese").ok);}
 @Test public void qualifiedCityUsesExactPlace()throws Exception{
   JSONObject a=new JSONObject().put("id",1).put("name","Porto Alegre").put("admin1","Rio Grande do Sul").put("country","Brasil").put("country_code","BR").put("feature_code","PPLA");
   JSONObject b=new JSONObject(a.toString()).put("id",2).put("admin1","Bahia");
   JSONArray data=new JSONArray().put(b).put(a);
   assertEquals("Porto Alegre",OnlineResearch.weatherCityName("Porto Alegre, Rio Grande do Sul"));
   assertEquals(1,OnlineResearch.resolveWeatherLocation(data,"Porto Alegre, RS").getInt("id"));
   assertEquals(1,OnlineResearch.resolveWeatherLocation(data,"Porto Alegre, Rio Grande do Sul").getInt("id"));
   assertNull(OnlineResearch.resolveWeatherLocation(data,"Porto Alegre"));
   assertNull(OnlineResearch.resolveWeatherLocation(data,"Porto Alegre, Paraná"));
 }
 @Test public void weatherSummaryPreservesRealSources(){
   OnlineResearch.Result raw=new OnlineResearch.Result("Open-Meteo","Previsão: 20 °C","https://open-meteo.com/","",true);
   OnlineResearch.Result summary=new OnlineResearch.Result("Gemini + Open-Meteo","Interpretação","ignored","",true);
   OnlineResearch.Result hit=OnlineResearch.weatherWithSummary(raw,summary);
   assertEquals("Gemini + Open-Meteo",hit.provider);assertEquals(raw.sources,hit.sources);assertTrue(hit.text.contains(raw.text));assertTrue(hit.suggestions.isEmpty());
 }
 @Test public void tomorrowIndex()throws Exception{JSONObject d=new JSONObject("{\"daily\":{\"time\":[\"2026-12-02\",\"2026-12-03\"],\"temperature_2m_min\":[10,11],\"temperature_2m_max\":[20,21],\"precipitation_probability_max\":[30,40]}}");assertTrue(OnlineResearch.parseMeteo(d,"Local",true,true,"https://open-meteo.com").text.contains("2026-12-03"));}
}
