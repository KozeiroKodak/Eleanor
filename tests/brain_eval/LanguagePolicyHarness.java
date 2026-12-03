package io.github.kozeirokodak.eleanor;
public final class LanguagePolicyHarness {
    private static void eq(String expected,String actual){if(!expected.equals(actual))throw new AssertionError(expected+" != "+actual);}
    public static void main(String[] args){
        eq("en-US",LanguagePolicy.input("How are you?","en-US","auto","pt-BR"));
        eq("en-US",LanguagePolicy.input("How are you?","","auto","pt-BR"));
        eq("pt-BR",LanguagePolicy.output("Can you answer me in Portuguese?","en-US"));
        eq("en-US",LanguagePolicy.output("Responda em inglês, por favor","pt-BR"));
        eq("es-ES",LanguagePolicy.output("¿Puedes responder en español?","es-ES"));
        eq("en-US",LanguagePolicy.output("What is Portuguese?","en-US"));
        eq("pt-BR",LanguagePolicy.input("Oi","","auto","pt-BR"));
        eq("en-US",LanguagePolicy.input("Hello","","auto","pt-BR"));
        eq("es-ES",LanguagePolicy.input("Hola","","auto","en-US"));
        eq("fr-FR",LanguagePolicy.input("Bonjour","","auto","pt-BR"));
        eq("pt-BR",LanguagePolicy.input("Obrigado","","auto","en-US"));
        eq("can you hear me?",CognitiveTurn.clean("Eleonor can you hear me?"));
        eq("fr-FR",LanguagePolicy.output("Bonjour","fr-FR"));
        eq("en-US",LanguagePolicy.input("Hello","","en-US","pt-BR"));
        if(!TranscriptContext.hearingCheck("Eleonor, can you hear me?"))throw new AssertionError("English hearing check");
        if(TranscriptContext.hearingCheck("Leonardo can you hear me?"))throw new AssertionError("third party");
        if(LanguagePolicy.supportsVosk("en-US"))throw new AssertionError("Portuguese-only Vosk");
        if(LanguagePolicy.instruction("Responda em português brasileiro. Não invente fatos.","en-US").contains("em português brasileiro"))throw new AssertionError("fixed language");
        if(!LanguagePolicy.instruction("Não invente fatos.","en-US").contains("Não invente fatos."))throw new AssertionError("policy lost");
        System.out.println("Multilingual host checks passed");
    }
}
