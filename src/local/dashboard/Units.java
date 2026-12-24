package local.dashboard;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.LinkedHashMap;
import java.util.Map;

/** The units of a contractor's rate list and the quantities in them, by the rules of COBIT, so that both apps come to the same figure. */
final class Units {
    private static final MathContext MATH=MathContext.DECIMAL128;

    /** How many lengths it takes, its size in metres, and the decimals it is rounded to. */
    static final class Unit {
        final String name; final int dimensions,decimals; final BigDecimal size;
        /** Weighed by length and bar dia, which counts twice. */ final boolean steel;
        private Unit(String name,int dimensions,String size,int decimals) { this(name,dimensions,size,decimals,false); }
        private Unit(String name,int dimensions,String size,int decimals,boolean steel) { this.name=name; this.dimensions=dimensions; this.size=new BigDecimal(size); this.decimals=decimals; this.steel=steel; }
        String needs() { return name+" needs "+(steel?"a length and a bar dia, or only the weight under Nos":dimensions==0?"only Nos":dimensions==1?"one length":dimensions==2?"two lengths":"three lengths"); }
    }
    private static final Map<String,Unit> ALL=new LinkedHashMap<>();
    static {
        for(Unit unit:new Unit[]{
            new Unit("Nos",0,"1",2), new Unit("Rft",1,"0.3048",2), new Unit("sq ft",2,"0.09290304",2), new Unit("cu ft",3,"0.028316846592",2),
            new Unit("brass",3,"2.8316846592",2), new Unit("Rm",1,"1",2), new Unit("sq m",2,"1",2), new Unit("cu m",3,"1",2),
            new Unit("kg",0,"1",2), new Unit("MT",0,"1",2), new Unit("bag",0,"1",2), new Unit("set",0,"1",2), new Unit("day",0,"1",2), new Unit("LS",0,"1",2)
        }) ALL.put(unit.name,unit);
    }

    private Units() { }

    static Unit of(SiteFile.Item item) { return item.shape.steel(item.unit,item.name)?new Unit(item.unit,2,item.unit.equals("MT")?"0.162":"0.000162",2,true):of(item.unit); }
    static Unit of(String name) { Unit unit=ALL.get(name); return unit==null?ALL.get("Nos"):unit; }

    /** The rounded quantity of {description, nos, length, breadth, height}. Null without figures; throws when its lengths do not suit the unit. */
    static BigDecimal quantity(String[] cells,Unit unit) {
        BigDecimal nos=Measurement.count(cells[1]),product=nos==null?BigDecimal.ONE:nos; int dimensions=0;
        for(int i=2;i<5;i++) if(!cells[i].isEmpty()) { product=product.multiply(new BigDecimal(cells[i]),MATH); dimensions++; if(unit.steel && i==3) product=product.multiply(new BigDecimal(cells[i]),MATH); }
        if(dimensions==0 && nos==null) return null;
        // Steel that was weighed.
        if(dimensions==0 && unit.steel) return product.setScale(unit.decimals,RoundingMode.HALF_UP);
        if(dimensions!=unit.dimensions) throw new IllegalArgumentException(unit.needs());
        return product.divide(unit.size,MATH).setScale(unit.decimals,RoundingMode.HALF_UP);
    }
}
