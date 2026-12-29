package com.bestgearsetup.data;

import java.util.Locale;

/**
 * Parses and formats GP amounts like "750k", "50m", "1.2b".
 */
public final class Budget {

private static final long THOUSAND=1_000, MILLION=1_000_000, BILLION=1_000_000_000;

private Budget(){}

/** @return the amount in GP, or -1 if the text is not a valid amount */
public static long parse(String text){
	if(text==null) return -1;
	String s=text.trim().toLowerCase(Locale.ROOT).replace(",","").replace(" ","");
	if(s.isEmpty()) return -1;
	long multiplier=1;
	char last=s.charAt(s.length()-1);
	if(last=='k' || last=='m' || last=='b'){
		multiplier=last=='k' ? THOUSAND : last=='m' ? MILLION : BILLION;
		s=s.substring(0,s.length()-1);
	}
	try {
		double value=Double.parseDouble(s);
		if(value<0 || !Double.isFinite(value)) return -1;
		return (long) Math.floor(value*multiplier);
	} catch(NumberFormatException e){
		return -1;
	}
}

/** The largest amount up to {@code gp} that {@link #format} shows without rounding up. */
public static long floorShown(long gp){
	long step=gp>=BILLION ? BILLION/100 : gp>=MILLION ? MILLION/100 : gp>=10_000 ? 10 : 1;
	return gp/step*step;
}

public static String format(long gp){
	if(gp>=BILLION) return trim((double) gp/BILLION)+"b";
	if(gp>=MILLION) return trim((double) gp/MILLION)+"m";
	if(gp>=10_000) return trim((double) gp/THOUSAND)+"k";
	return String.valueOf(gp);
}

private static String trim(double v){
	return String.format(Locale.ROOT,"%.2f",v).replaceFirst("\\.?0+$","");
}
}
