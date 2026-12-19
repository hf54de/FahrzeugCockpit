package de.stellantisapp;

final class MenuAvailability {
    static boolean allowed(int id,boolean busy){return !busy||id==7||id==8||id==11;}
}
