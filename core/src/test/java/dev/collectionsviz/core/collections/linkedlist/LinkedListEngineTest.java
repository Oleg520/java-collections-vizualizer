package dev.collectionsviz.core.collections.linkedlist;

import dev.collectionsviz.core.protocol.Trace;
import dev.collectionsviz.core.protocol.command.Element;
import dev.collectionsviz.core.protocol.command.Operation;
import dev.collectionsviz.core.protocol.command.OperationType;
import java.util.*;
import org.junit.jupiter.api.Test;
import static dev.collectionsviz.core.protocol.command.OperationType.*;
import static org.junit.jupiter.api.Assertions.*;

class LinkedListEngineTest {
    private static Trace<LinkedListSnapshot> run(LinkedListEngine e, OperationType type, Integer index, Object value) {
        Element element = switch (type) {
            case ADD, ADD_AT, SET_AT, INDEX_OF, LAST_INDEX_OF, REMOVE_VALUE, ADD_FIRST, ADD_LAST -> Element.of(value);
            default -> null;
        };
        return e.execute(Operation.array(type,index,element,null));
    }
    private static Trace<LinkedListSnapshot> run(LinkedListEngine e,OperationType type){return run(e,type,null,null);}
    private static List<Object> values(LinkedListSnapshot s){return s.nodes().stream().<Object>map(n->switch(n.element().type()){
        case NULL -> null; case STRING -> n.element().value(); case INTEGER -> Integer.valueOf(n.element().value());
    }).toList();}
    private static void invariant(LinkedListSnapshot s){
        assertEquals(s.size(),s.nodes().size());
        assertEquals(s.size(),s.nodes().stream().map(LinkedNode::id).distinct().count());
        assertEquals(s.size()==0?null:s.nodes().getFirst().id(),s.firstId());
        assertEquals(s.size()==0?null:s.nodes().getLast().id(),s.lastId());
        for(int i=0;i<s.size();i++){var n=s.nodes().get(i);assertEquals(i==0?null:s.nodes().get(i-1).id(),n.prevId());assertEquals(i+1==s.size()?null:s.nodes().get(i+1).id(),n.nextId());}
    }

    @Test void contractOperationsNullSearchAndStableIdentity(){
        var e=new LinkedListEngine();
        assertEquals(List.of(),values(e.snapshot()));
        run(e,ADD,null,"A");run(e,ADD,null,null);run(e,ADD_AT,1,"A");
        assertEquals(Arrays.asList("A","A",null),values(e.snapshot()));
        long id=e.snapshot().nodes().get(1).id();
        var replace=run(e,SET_AT,1,7);
        assertEquals(id,e.snapshot().nodes().get(1).id());
        assertEquals(Element.of("A"),replace.result().element());
        assertEquals(0,run(e,LAST_INDEX_OF,null,"A").result().intValue());
        assertEquals(1,run(e,INDEX_OF,null,7).result().intValue());
        assertEquals(true,run(e,REMOVE_VALUE,null,null).result().booleanValue());
        assertEquals(false,run(e,REMOVE_VALUE,null,"missing").result().booleanValue());
        assertEquals(Element.of("A"),run(e,REMOVE_AT,0,null).result().element());
        invariant(e.snapshot());
        run(e,CLEAR);assertEquals(0,e.snapshot().size());invariant(e.snapshot());
        run(e,RESET);assertEquals(0,e.snapshot().size());
    }

    @Test void nearestEndTraversalAndDequeOperations(){
        var e=new LinkedListEngine();for(int i=0;i<6;i++)run(e,ADD,null,i);
        var nearFirst=run(e,GET_AT,1,null);var nearLast=run(e,GET_AT,4,null);
        assertEquals(List.of("next"),nearFirst.steps().stream().filter(s->s.event().equals("LINK_TRAVERSED")).map(s->s.details().get("direction")).toList());
        assertEquals(List.of("prev"),nearLast.steps().stream().filter(s->s.event().equals("LINK_TRAVERSED")).map(s->s.details().get("direction")).toList());
        assertEquals(Element.of(0),run(e,GET_FIRST).result().element());
        assertEquals(Element.of(5),run(e,GET_LAST).result().element());
        run(e,ADD_FIRST,null,"head");run(e,ADD_LAST,null,"tail");
        assertEquals(Element.of("head"),run(e,REMOVE_FIRST).result().element());
        assertEquals(Element.of("tail"),run(e,REMOVE_LAST).result().element());
        invariant(e.snapshot());
    }

    @Test void snapshotsAreImmutableAndLimitRejectsBeforeMutation(){
        var e=new LinkedListEngine();run(e,ADD,null,"A");var previous=e.snapshot();
        run(e,ADD_FIRST,null,"B");assertEquals(1,previous.size());assertEquals("A",previous.nodes().getFirst().element().value());
        for(int i=e.snapshot().size();i<LinkedListEngine.MAX_SIZE;i++)run(e,ADD,null,i);
        previous=e.snapshot();assertThrows(IllegalArgumentException.class,()->run(e,ADD,null,"overflow"));assertEquals(previous,e.snapshot());
        assertThrows(IllegalArgumentException.class,()->new LinkedListEngine(5));
        assertThrows(IllegalArgumentException.class,()->run(new LinkedListEngine(),GET_FIRST));
        invariant(e.snapshot());
    }

    @Test void clearRecordsEachLinkTraversalAndKeepsEverySemanticFrameValid(){
        var e=new LinkedListEngine();
        for(int i=0;i<3;i++)run(e,ADD,null,i);
        var clear=run(e,CLEAR);
        assertEquals(2,clear.steps().stream().filter(s->s.event().equals("LINK_TRAVERSED")).count());
        assertEquals(3,clear.steps().stream().filter(s->s.event().equals("NODE_REMOVED")).count());
        clear.steps().forEach(step->invariant(step.snapshot()));
        assertEquals(0,clear.committed().size());
    }

    @Test void maximumSizeKeepsTraversalAndSearchTracesBoundedAndInspectable(){
        var e=new LinkedListEngine();
        for(int i=0;i<LinkedListEngine.MAX_SIZE;i++)run(e,ADD,null,i);
        var indexed=run(e,GET_AT,64,null);
        assertEquals(63,indexed.steps().stream().filter(s->s.event().equals("LINK_TRAVERSED")).count());
        var search=run(e,INDEX_OF,null,"absent");
        assertEquals(128,search.steps().stream().filter(s->s.event().equals("ELEMENT_COMPARED")).count());
        assertEquals(127,search.steps().stream().filter(s->s.event().equals("LINK_TRAVERSED")).count());
        invariant(e.snapshot());
    }

    @Test void seededOperationsMatchOpenJdkLinkedList(){
        var actual=new LinkedListEngine();
        var expected=new java.util.LinkedList<Object>();
        var random=new Random(21);
        Object[] values={null,"x","y",0,1,-1};
        for(int step=0;step<4000;step++){
            int kind=random.nextInt(15);
            if(expected.size()==LinkedListEngine.MAX_SIZE && (kind==0 || kind==1 || kind==8 || kind==9)) kind=14;
            Object value=values[random.nextInt(values.length)];
            switch(kind){
                case 0 -> {run(actual,ADD,null,value);assertTrue(expected.add(value));}
                case 1 -> {int i=random.nextInt(expected.size()+1);run(actual,ADD_AT,i,value);expected.add(i,value);}
                case 2 -> {if(!expected.isEmpty()){int i=random.nextInt(expected.size());assertEquals(Element.of(expected.get(i)),run(actual,GET_AT,i,null).result().element());}}
                case 3 -> {if(!expected.isEmpty()){int i=random.nextInt(expected.size());assertEquals(Element.of(expected.set(i,value)),run(actual,SET_AT,i,value).result().element());}}
                case 4 -> {if(!expected.isEmpty()){int i=random.nextInt(expected.size());assertEquals(Element.of(expected.remove(i)),run(actual,REMOVE_AT,i,null).result().element());}}
                case 5 -> assertEquals(expected.remove(value),run(actual,REMOVE_VALUE,null,value).result().booleanValue());
                case 6 -> assertEquals(expected.indexOf(value),run(actual,INDEX_OF,null,value).result().intValue());
                case 7 -> assertEquals(expected.lastIndexOf(value),run(actual,LAST_INDEX_OF,null,value).result().intValue());
                case 8 -> {run(actual,ADD_FIRST,null,value);expected.addFirst(value);}
                case 9 -> {run(actual,ADD_LAST,null,value);expected.addLast(value);}
                case 10 -> {if(!expected.isEmpty())assertEquals(Element.of(expected.getFirst()),run(actual,GET_FIRST).result().element());}
                case 11 -> {if(!expected.isEmpty())assertEquals(Element.of(expected.getLast()),run(actual,GET_LAST).result().element());}
                case 12 -> {if(!expected.isEmpty())assertEquals(Element.of(expected.removeFirst()),run(actual,REMOVE_FIRST).result().element());}
                case 13 -> {if(!expected.isEmpty())assertEquals(Element.of(expected.removeLast()),run(actual,REMOVE_LAST).result().element());}
                case 14 -> {run(actual,CLEAR);expected.clear();}
                default -> throw new AssertionError(kind);
            }
            assertEquals(expected,values(actual.snapshot()),"state after seeded step "+step);
            invariant(actual.snapshot());
        }
    }
}
