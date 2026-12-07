package br.com.garagemts7;

final class VehicleCatalog {
    static final String[] NAMES = {"Sedã", "Hatch", "SUV", "Citroën Aircross", "Volkswagen Gol",
            "Fiat Uno Way", "Chevrolet Onix", "Hyundai HB20", "Renault Duster", "Toyota Corolla",
            "Volkswagen Polo", "Fiat Argo", "Fiat Mobi", "Peugeot 208",
            "Chevrolet Tracker", "Volkswagen T-Cross", "Jeep Renegade", "Hyundai Creta",
            "Fiat Strada", "Toyota Hilux", "Honda Civic", "Nissan Kicks"};

    private static final int[] ART = {R.drawable.vehicle_gol, R.drawable.vehicle_uno,
            R.drawable.vehicle_onix, R.drawable.vehicle_hb20, R.drawable.vehicle_duster, R.drawable.vehicle_corolla,
            R.drawable.vehicle_polo, R.drawable.vehicle_argo, R.drawable.vehicle_mobi, R.drawable.vehicle_peugeot208,
            R.drawable.vehicle_tracker, R.drawable.vehicle_tcross, R.drawable.vehicle_renegade, R.drawable.vehicle_creta,
            R.drawable.vehicle_strada, R.drawable.vehicle_hilux, R.drawable.vehicle_civic, R.drawable.vehicle_kicks};

    private static final int[][] WHEELS = {
        {58, 507, 43, 91, 0, 482, 547, 62, 116, -6},
        {58, 499, 43, 91, 0, 449, 549, 65, 116, -6},
        {54, 496, 43, 87, 0, 445, 554, 58, 112, -6},
        {62, 492, 40, 87, 0, 496, 546, 62, 112, -6},
        {62, 477, 43, 91, 0, 478, 546, 62, 119, -6},
        {69, 487, 43, 87, 0, 463, 548, 58, 112, -6},
        {55, 506, 40, 78, 0, 472, 556, 59, 99, -7},
        {41, 490, 38, 74, 0, 432, 564, 54, 96, -6},
        {43, 470, 40, 78, 0, 419, 558, 60, 104, -5},
        {28, 494, 37, 71, 0, 454, 565, 56, 93, -6},
        {55, 508, 40, 84, 0, 460, 560, 59, 99, -6},
        {41, 494, 41, 82, 0, 422, 554, 60, 104, -6},
        {41, 486, 41, 79, 0, 414, 561, 60, 98, -6},
        {39, 497, 39, 76, 0, 431, 578, 54, 97, -6},
        {85, 496, 40, 76, 0, 517, 545, 58, 98, -6},
        {95, 476, 43, 80, 0, 513, 541, 61, 102, -6},
        {48, 521, 39, 76, 0, 431, 570, 55, 91, -5},
        {31, 488, 40, 77, 0, 457, 556, 58, 102, -6}
    };

    static int[] wheels(int resource) {
        for (int i = 0; i < ART.length; i++) {
            if (ART[i] == resource) return WHEELS[i];
        }
        return null;
    }

    static int image(int model) {
        if (model == 3) return R.drawable.aircross_estudio;
        return model >= 4 && model - 4 < ART.length ? ART[model - 4] : 0;
    }
}
