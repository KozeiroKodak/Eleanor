package io.github.kozeirokodak.eleanor;

import org.junit.Test;
import static org.junit.Assert.*;

public class OtaExpressLedgerTest {
    private static String chars(char value,int count){StringBuilder out=new StringBuilder();while(count-->0)out.append(value);return out.toString();}
    private static OtaExpressLedger.Artifact artifact(String channel,long sequence,long code,char hash){return new OtaExpressLedger.Artifact(channel,sequence,code,"0.1."+code+"-preview",chars(hash,64),chars('c',64),chars('f',40),22,1,1,chars('d',64));}
    private static OtaExpressLedger.Artifact preview(long sequence,long code,char hash){return artifact(OtaExpressLedger.PREVIEW,sequence,code,hash);}

    @Test public void bootstrapIsIdempotentAndAtomicRoundTrip() throws Exception {
        OtaExpressLedger ledger=new OtaExpressLedger();
        assertTrue(ledger.bootstrapLegacy(36,"0.1.34-alpha",chars('c',64),21));
        assertFalse(ledger.bootstrapLegacy(36,"0.1.34-alpha",chars('c',64),21));
        OtaExpressLedger restored=OtaExpressLedger.parse(ledger.json());
        assertEquals(36,restored.globalCode());
        assertEquals("legacy",restored.channel(OtaExpressLedger.LEGACY).channel);
    }

    @Test public void previewRejectsReplayConflictAndCertificateChange(){
        OtaExpressLedger ledger=new OtaExpressLedger();ledger.bootstrapLegacy(36,"0.1.34-alpha",chars('c',64),21);
        assertTrue(ledger.stagePreview(preview(1,36,'a')));assertFalse(ledger.stagePreview(preview(1,36,'a')));
        try{ledger.stagePreview(preview(1,36,'b'));fail("conflicting replay accepted");}catch(IllegalArgumentException expected){}
        OtaExpressLedger.Artifact wrongCert=new OtaExpressLedger.Artifact(OtaExpressLedger.PREVIEW,2,37,"0.1.37-preview",chars('b',64),chars('e',64),chars('f',40),23,1,1,chars('d',64));
        try{ledger.stagePreview(wrongCert);fail("certificate change accepted");}catch(IllegalArgumentException expected){}
    }

    @Test public void officialPromotesExactPreviewWithoutRebuild() throws Exception {
        OtaExpressLedger ledger=new OtaExpressLedger();ledger.bootstrapLegacy(36,"0.1.34-alpha",chars('c',64),21);
        OtaExpressLedger.Artifact first=preview(1,36,'a');ledger.stagePreview(first);ledger.promoteOfficial(2);
        assertTrue(first.sameBinary(ledger.channel(OtaExpressLedger.OFFICIAL)));
        ledger.stagePreview(preview(3,37,'b'));
        OtaExpressLedger restored=OtaExpressLedger.parse(ledger.json());
        assertEquals(36,restored.channel(OtaExpressLedger.OFFICIAL).code);
        assertEquals(37,restored.channel(OtaExpressLedger.PREVIEW).code);
    }

    @Test public void monotonicHighWaterBlocksDowngrade(){
        OtaExpressLedger ledger=new OtaExpressLedger();ledger.bootstrapLegacy(36,"0.1.34-alpha",chars('c',64),21);ledger.stagePreview(preview(4,37,'a'));
        try{ledger.stagePreview(preview(3,38,'b'));fail("sequence downgrade accepted");}catch(IllegalArgumentException expected){}
        try{ledger.stagePreview(preview(5,35,'b'));fail("version downgrade accepted");}catch(IllegalArgumentException expected){}
    }

    @Test public void channelsHaveIndependentSequenceAndPreservePreview()throws Exception{
        OtaExpressLedger ledger=new OtaExpressLedger();ledger.bootstrapLegacy(36,"0.1.34-alpha",chars('c',64),22);OtaExpressLedger.Artifact p=preview(100,37,'a');ledger.stagePreview(p);
        assertTrue(ledger.stageOfficial(artifact(OtaExpressLedger.OFFICIAL,1,37,'a')));assertEquals(100,ledger.highWater(OtaExpressLedger.PREVIEW));assertEquals(1,ledger.highWater(OtaExpressLedger.OFFICIAL));assertTrue(p.sameBinary(ledger.channel(OtaExpressLedger.PREVIEW)));
        OtaExpressLedger restored=OtaExpressLedger.parse(ledger.json());assertEquals(2,new org.json.JSONObject(restored.json()).getInt("schema"));
    }

    @Test public void sameCodeDifferentBytesCannotCrossChannels(){
        OtaExpressLedger ledger=new OtaExpressLedger();ledger.bootstrapLegacy(36,"0.1.34-alpha",chars('c',64),22);ledger.stagePreview(preview(1,37,'a'));
        try{ledger.stagePreview(preview(2,37,'b'));fail("same-version rebuild accepted");}catch(IllegalArgumentException expected){}
        try{ledger.stageOfficial(artifact(OtaExpressLedger.OFFICIAL,1,37,'b'));fail("cross-channel conflict accepted");}catch(IllegalArgumentException expected){}
    }
}
