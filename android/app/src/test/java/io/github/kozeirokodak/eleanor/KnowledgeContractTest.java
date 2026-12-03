package io.github.kozeirokodak.eleanor;
import org.junit.Test;import static org.junit.Assert.*;import java.util.*;
public class KnowledgeContractTest {
 @Test public void schemaHasEvidenceLifecycleAndInactiveSyncPreparation(){String all=String.join("\n",KnowledgeStore.schema());for(String table:Arrays.asList("knowledge_items","evidence","knowledge_dependencies","learning_events","sync_tombstones"))assertTrue(all.contains(table));assertTrue(all.contains("ON DELETE CASCADE"));assertTrue(all.contains("needs_revalidation"));}
 @Test public void identifiersAreDeterministic(){assertEquals(KnowledgeStore.fingerprint("x"),KnowledgeStore.fingerprint("x"));assertNotEquals(KnowledgeStore.fingerprint("x"),KnowledgeStore.fingerprint("y"));}
}
