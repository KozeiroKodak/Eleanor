"""Public live endpoint smoke, non-blocking for third-party outages; no secret needed."""
import json, urllib.request, urllib.parse
def get(url):
    req=urllib.request.Request(url,headers={"User-Agent":"Eleanor-Android/0.1.15 (personal assistant; https://github.com/KozeiroKodak/Eleanor)","Accept":"application/json"})
    with urllib.request.urlopen(req,timeout=8) as res:
        body=res.read(262145)
        assert len(body)<=262144
        return json.loads(body)
def verify(name,fn):
    try:
        assert fn()
        print(name+": verified")
    except Exception as ex:
        print(name+": unavailable or unexpected: "+type(ex).__name__)
verify("Wikipedia",lambda: bool(get("https://pt.wikipedia.org/w/api.php?action=query&generator=search&gsrnamespace=0&gsrlimit=3&prop=extracts%7Cinfo&exintro=1&explaintext=1&exchars=1200&inprop=url&format=json&formatversion=2&gsrsearch=fotoss%C3%ADntese")["query"]["pages"][0]["extract"]))
verify("DuckDuckGo",lambda: bool(get("https://api.duckduckgo.com/?format=json&no_html=1&no_redirect=1&skip_disambig=1&q=Albert+Einstein").get("AbstractText")))
verify("Open-Meteo geocoding",lambda: bool(get("https://geocoding-api.open-meteo.com/v1/search?count=5&language=pt&format=json&name=Porto+Alegre%2C+RS").get("results")))
verify("Open-Meteo forecast",lambda: len(get("https://api.open-meteo.com/v1/forecast?latitude=-30.03&longitude=-51.23&current=temperature_2m,relative_humidity_2m,precipitation,wind_speed_10m&daily=temperature_2m_max,temperature_2m_min,precipitation_probability_max&timezone=auto&forecast_days=2")["daily"]["time"])==2)
print("Gemini: requires user API key; not tested live")
