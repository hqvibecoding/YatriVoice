package com.example.data.rail

import com.example.core.TimeUtils
import com.example.domain.model.LiveDataState
import com.example.domain.model.RunWindowState
import com.example.domain.model.Station
import com.example.domain.model.Train
import com.example.domain.model.TrainRun
import com.example.domain.model.TrainRunScheduleOption
import com.example.domain.model.TrainRunningStatus
import com.example.domain.model.TrainStop
import com.example.domain.model.UserAccount
import java.util.Calendar
import java.util.Date

object IndianRailCatalog {
    const val CATALOG_PROVENANCE_NOTE =
        "Curated Offline Reference Timetable (Not Live NTES Data)"

    val stations: List<Station> = listOf(
        // North & NCR
        Station("st_ndls", "NDLS", "New Delhi", "New Delhi", 28.6429, 77.2191, listOf("1", "2", "3", "4", "5", "8", "12", "16")),
        Station("st_nzm", "NZM", "Hazrat Nizamuddin", "New Delhi", 28.5880, 77.2535, listOf("1", "2", "3", "4", "5", "6", "7")),
        Station("st_dli", "DLI", "Old Delhi Junction", "New Delhi", 28.6619, 77.2278, listOf("1", "2", "3", "4", "8", "12", "16")),
        Station("st_anvt", "ANVT", "Anand Vihar Terminal", "New Delhi", 28.6469, 77.3160, listOf("1", "2", "3", "4", "5", "6", "7")),
        Station("st_cdg", "CDG", "Chandigarh Junction", "Chandigarh", 30.7019, 76.8213, listOf("1", "2", "3", "4", "5", "6")),
        Station("st_umb", "UMB", "Ambala Cantt Junction", "Ambala", 30.3379, 76.8295, listOf("1", "2", "3", "4", "6", "7")),
        Station("st_ldh", "LDH", "Ludhiana Junction", "Ludhiana", 30.9120, 75.8473, listOf("1", "2", "3", "4", "5", "7")),
        Station("st_asr", "ASR", "Amritsar Junction", "Amritsar", 31.6331, 74.8673, listOf("1", "2", "3", "4", "5", "6")),
        Station("st_jat", "JAT", "Jammu Tawi", "Jammu", 32.7073, 74.8805, listOf("1", "2", "3")),
        Station("st_svdk", "SVDK", "Shri Mata Vaishno Devi Katra", "Katra", 32.9873, 74.9255, listOf("1", "2", "3")),
        Station("st_hw", "HW", "Haridwar Junction", "Haridwar", 29.9479, 78.1558, listOf("1", "2", "3", "4", "6")),
        Station("st_ddn", "DDN", "Dehradun", "Dehradun", 30.3142, 78.0338, listOf("1", "2", "3", "4")),
        Station("st_lko", "LKO", "Lucknow Charbagh NR", "Lucknow", 26.8318, 80.9191, listOf("1", "2", "3", "4", "6", "9")),
        Station("st_cnb", "CNB", "Kanpur Central", "Kanpur", 26.4539, 80.3512, listOf("1", "2", "3", "4", "6", "9")),
        Station("st_gkp", "GKP", "Gorakhpur Junction", "Gorakhpur", 26.7595, 83.3812, listOf("1", "2", "3", "4", "7", "9")),
        Station("st_ayc", "AYC", "Ayodhya Cantt", "Ayodhya", 26.7745, 82.1419, listOf("1", "2", "3", "4")),
        Station("st_pryj", "PRYJ", "Prayagraj Junction", "Prayagraj", 25.4465, 81.8299, listOf("1", "2", "3", "4", "6", "10")),
        Station("st_bsb", "BSB", "Varanasi Junction", "Varanasi", 25.3270, 82.9866, listOf("1", "2", "3", "4", "5", "9")),
        Station("st_ddu", "DDU", "Pt. Deen Dayal Upadhyaya Jn", "Mughalsarai", 25.2804, 83.1194, listOf("1", "2", "3", "4", "6", "8")),
        Station("st_agc", "AGC", "Agra Cantt", "Agra", 27.1583, 77.9896, listOf("1", "2", "3", "4", "5", "6")),
        Station("st_mtj", "MTJ", "Mathura Junction", "Mathura", 27.4796, 77.6740, listOf("1", "2", "3", "4", "7", "10")),
        Station("st_gwl", "GWL", "Gwalior Junction", "Gwalior", 26.2144, 78.1816, listOf("1", "2", "3", "4")),
        Station("st_vglj", "VGLJ", "Virangana Lakshmibai Jhansi", "Jhansi", 25.4358, 78.5542, listOf("1", "2", "3", "4", "5", "8")),

        // South India (Karnataka, Tamil Nadu, Telangana, Andhra Pradesh, Kerala)
        Station("st_sbc", "SBC", "KSR Bengaluru City", "Bengaluru", 12.9781, 77.5697, listOf("1", "2", "3", "4", "5", "6", "7", "8", "10")),
        Station("st_ypr", "YPR", "Yesvantpur Junction", "Bengaluru", 13.0238, 77.5504, listOf("1", "2", "3", "4", "5", "6")),
        Station("st_smvb", "SMVB", "SMVT Bengaluru", "Bengaluru", 13.0056, 77.6533, listOf("1", "2", "3", "4", "5", "6", "7")),
        Station("st_bnc", "BNC", "Bengaluru Cantt", "Bengaluru", 12.9936, 77.5980, listOf("1", "2", "3", "4")),
        Station("st_mys", "MYS", "Mysuru Junction", "Mysuru", 12.3156, 76.6458, listOf("1", "2", "3", "4", "6")),
        Station("st_ubl", "UBL", "SSS Hubballi Junction", "Hubballi", 15.3458, 75.1497, listOf("1", "2", "3", "4", "5", "8")),
        Station("st_bgm", "BGM", "Belagavi", "Belagavi", 15.8442, 74.5131, listOf("1", "2", "3")),
        Station("st_maq", "MAQ", "Mangaluru Central", "Mangaluru", 12.8639, 74.8424, listOf("1", "2", "3", "4")),
        Station("st_mas", "MAS", "Puratchi Thalaivar Dr. MGR Central", "Chennai", 13.0827, 80.2755, listOf("1", "2", "3", "4", "5", "8", "11")),
        Station("st_ms", "MS", "Chennai Egmore", "Chennai", 13.0777, 80.2615, listOf("1", "2", "4", "5", "7", "11")),
        Station("st_tbm", "TBM", "Tambaram", "Chennai", 12.9255, 80.1180, listOf("1", "2", "3", "4", "6", "8")),
        Station("st_kpd", "KPD", "Katpadi Junction", "Vellore", 12.9718, 79.1382, listOf("1", "2", "3", "4", "5")),
        Station("st_sa", "SA", "Salem Junction", "Salem", 11.6708, 78.1118, listOf("1", "2", "3", "4", "5")),
        Station("st_ed", "ED", "Erode Junction", "Erode", 11.3282, 77.7267, listOf("1", "2", "3", "4")),
        Station("st_cbe", "CBE", "Coimbatore Junction", "Coimbatore", 10.9967, 76.9668, listOf("1", "2", "3", "4", "5", "6")),
        Station("st_mdu", "MDU", "Madurai Junction", "Madurai", 9.9195, 78.1101, listOf("1", "2", "3", "4", "5", "6")),
        Station("st_tpj", "TPJ", "Tiruchchirappalli Junction", "Tiruchirappalli", 10.7939, 78.6852, listOf("1", "2", "3", "4", "5", "7")),
        Station("st_ncj", "NCJ", "Nagercoil Junction", "Nagercoil", 8.1657, 77.4413, listOf("1", "2", "3", "4")),
        Station("st_tpty", "TPTY", "Tirupati", "Tirupati", 13.6285, 79.4204, listOf("1", "2", "3", "4", "5")),
        Station("st_bza", "BZA", "Vijayawada Junction", "Vijayawada", 16.5186, 80.6198, listOf("1", "2", "3", "4", "7", "10")),
        Station("st_vskp", "VSKP", "Visakhapatnam Junction", "Visakhapatnam", 17.7219, 83.2896, listOf("1", "2", "3", "4", "6", "8")),
        Station("st_sc", "SC", "Secunderabad Junction", "Hyderabad", 17.4337, 78.5016, listOf("1", "2", "3", "4", "7", "10")),
        Station("st_hyb", "HYB", "Hyderabad Deccan Nampally", "Hyderabad", 17.3924, 78.4673, listOf("1", "2", "3", "4", "5")),
        Station("st_kcg", "KCG", "Kacheguda", "Hyderabad", 17.3886, 78.4981, listOf("1", "2", "3", "4", "5")),
        Station("st_wl", "WL", "Warangal", "Warangal", 17.9689, 79.6075, listOf("1", "2", "3", "4")),
        Station("st_ers", "ERS", "Ernakulam Junction South", "Kochi", 9.9690, 76.2909, listOf("1", "2", "3", "4", "5", "6")),
        Station("st_tvc", "TVC", "Thiruvananthapuram Central", "Thiruvananthapuram", 8.4875, 76.9525, listOf("1", "2", "3", "4", "5")),
        Station("st_qln", "QLN", "Kollam Junction", "Kollam", 8.8851, 76.5944, listOf("1", "2", "3", "4", "5")),
        Station("st_clt", "CLT", "Kozhikode", "Kozhikode", 11.2470, 75.7805, listOf("1", "2", "3", "4")),
        Station("st_srr", "SRR", "Shoranur Junction", "Shoranur", 10.7611, 76.2712, listOf("1", "2", "3", "4", "5", "7")),

        // West & Central India
        Station("st_mmct", "MMCT", "Mumbai Central", "Mumbai", 18.9712, 72.8195, listOf("1", "2", "3", "4", "5")),
        Station("st_csmt", "CSMT", "Chhatrapati Shivaji Maharaj Terminus", "Mumbai", 18.9398, 72.8355, listOf("1", "2", "3", "4", "7", "14", "18")),
        Station("st_ltt", "LTT", "Lokmanya Tilak Terminus", "Mumbai", 19.0700, 72.8911, listOf("1", "2", "3", "4", "5")),
        Station("st_bdts", "BDTS", "Bandra Terminus", "Mumbai", 19.0623, 72.8407, listOf("1", "2", "3", "4", "5", "7")),
        Station("st_tna", "TNA", "Thane", "Thane", 19.1860, 72.9759, listOf("1", "2", "3", "4", "5", "8", "10")),
        Station("st_pnvl", "PNVL", "Panvel Junction", "Navi Mumbai", 18.9905, 73.1213, listOf("1", "2", "3", "4", "6", "7")),
        Station("st_pune", "PUNE", "Pune Junction", "Pune", 18.5289, 73.8745, listOf("1", "2", "3", "4", "5", "6")),
        Station("st_sur", "SUR", "Solapur", "Solapur", 17.6697, 75.8942, listOf("1", "2", "3", "4", "5")),
        Station("st_nk", "NK", "Nashik Road", "Nashik", 19.9465, 73.8414, listOf("1", "2", "3", "4")),
        Station("st_bsl", "BSL", "Bhusaval Junction", "Bhusaval", 21.0457, 75.7867, listOf("1", "2", "3", "4", "6", "8")),
        Station("st_kop", "KOP", "CSMT Kolhapur", "Kolhapur", 16.7024, 74.2385, listOf("1", "2", "3", "4")),
        Station("st_mao", "MAO", "Madgaon Junction", "Goa", 15.2683, 73.9693, listOf("1", "2", "3", "4")),
        Station("st_adi", "ADI", "Ahmedabad Junction", "Ahmedabad", 23.0268, 72.6010, listOf("1", "2", "3", "4", "7", "9", "12")),
        Station("st_brc", "BRC", "Vadodara Junction", "Vadodara", 22.3107, 73.1812, listOf("1", "2", "3", "4", "6")),
        Station("st_st", "ST", "Surat", "Surat", 21.2051, 72.8406, listOf("1", "2", "3", "4")),
        Station("st_rjt", "RJT", "Rajkot Junction", "Rajkot", 22.3125, 70.8022, listOf("1", "2", "3", "4", "5")),
        Station("st_jam", "JAM", "Jamnagar", "Jamnagar", 22.4820, 70.0680, listOf("1", "2", "3")),
        Station("st_jp", "JP", "Jaipur Junction", "Jaipur", 26.9197, 75.7878, listOf("1", "2", "3", "4", "5", "7")),
        Station("st_ju", "JU", "Jodhpur Junction", "Jodhpur", 26.2839, 73.0235, listOf("1", "2", "3", "4", "5")),
        Station("st_udz", "UDZ", "Udaipur City", "Udaipur", 24.5685, 73.6994, listOf("1", "2", "3", "4")),
        Station("st_aii", "AII", "Ajmer Junction", "Ajmer", 26.4563, 74.6376, listOf("1", "2", "3", "4", "5")),
        Station("st_bkn", "BKN", "Bikaner Junction", "Bikaner", 28.0170, 73.3102, listOf("1", "2", "3", "4", "6")),
        Station("st_kota", "KOTA", "Kota Junction", "Kota", 25.2229, 75.8814, listOf("1", "2", "3", "4")),
        Station("st_swm", "SWM", "Sawai Madhopur Junction", "Sawai Madhopur", 26.0173, 76.3554, listOf("1", "2", "3", "4")),
        Station("st_bpl", "BPL", "Bhopal Junction", "Bhopal", 23.2687, 77.4138, listOf("1", "2", "3", "4", "5", "6")),
        Station("st_rkmp", "RKMP", "Rani Kamalapati", "Bhopal", 23.2212, 77.4391, listOf("1", "2", "3", "4", "5")),
        Station("st_jbp", "JBP", "Jabalpur Junction", "Jabalpur", 23.1656, 79.9510, listOf("1", "2", "3", "4", "6")),
        Station("st_et", "ET", "Itarsi Junction", "Itarsi", 22.6079, 77.7647, listOf("1", "2", "3", "4", "5", "7")),
        Station("st_indb", "INDB", "Indore Junction", "Indore", 22.7169, 75.8689, listOf("1", "2", "3", "4", "6")),
        Station("st_ujn", "UJN", "Ujjain Junction", "Ujjain", 23.1790, 75.7810, listOf("1", "2", "3", "4", "8")),
        Station("st_ngp", "NGP", "Nagpur Junction", "Nagpur", 21.1520, 79.0887, listOf("1", "2", "3", "4", "6", "8")),
        Station("st_r", "R", "Raipur Junction", "Raipur", 21.2568, 81.6295, listOf("1", "2", "3", "4", "5", "7")),
        Station("st_bsp", "BSP", "Bilaspur Junction", "Bilaspur", 22.0628, 82.1636, listOf("1", "2", "3", "4", "6", "8")),

        // East & North-East India
        Station("st_hwh", "HWH", "Howrah Junction", "Kolkata", 22.5839, 88.3426, listOf("1", "2", "4", "9", "15", "22")),
        Station("st_sdah", "SDAH", "Sealdah", "Kolkata", 22.5673, 88.3709, listOf("1", "2", "4", "9", "14", "21")),
        Station("st_koaa", "KOAA", "Kolkata Chitpur", "Kolkata", 22.6015, 88.3836, listOf("1", "2", "3", "4", "5")),
        Station("st_kgp", "KGP", "Kharagpur Junction", "Kharagpur", 22.3406, 87.3266, listOf("1", "2", "3", "5", "8")),
        Station("st_dhn", "DHN", "Dhanbad Junction", "Dhanbad", 23.7905, 86.4285, listOf("1", "2", "3", "4", "7")),
        Station("st_tata", "TATA", "Tatanagar Junction", "Jamshedpur", 22.7689, 86.1973, listOf("1", "2", "3", "4", "5")),
        Station("st_rnc", "RNC", "Ranchi Junction", "Ranchi", 23.3522, 85.3340, listOf("1", "2", "3", "4", "5")),
        Station("st_pnbe", "PNBE", "Patna Junction", "Patna", 25.6030, 85.1376, listOf("1", "2", "3", "4", "8", "10")),
        Station("st_gaya", "GAYA", "Gaya Junction", "Gaya", 24.8035, 84.9994, listOf("1", "2", "3", "4", "7")),
        Station("st_mfp", "MFP", "Muzaffarpur Junction", "Muzaffarpur", 26.1226, 85.3827, listOf("1", "2", "3", "4", "6")),
        Station("st_dbg", "DBG", "Darbhanga Junction", "Darbhanga", 26.1539, 85.9016, listOf("1", "2", "3", "4", "5")),
        Station("st_bbs", "BBS", "Bhubaneswar", "Bhubaneswar", 20.2665, 85.8435, listOf("1", "2", "3", "4", "6")),
        Station("st_puri", "PURI", "Puri", "Puri", 19.8065, 85.8390, listOf("1", "2", "3", "4", "8")),
        Station("st_njp", "NJP", "New Jalpaiguri", "Siliguri", 26.6836, 88.4437, listOf("1", "2", "3", "4", "5")),
        Station("st_ghy", "GHY", "Guwahati", "Guwahati", 26.1820, 91.7510, listOf("1", "2", "3", "4", "5", "7")),
        Station("st_dbrg", "DBRG", "Dibrugarh", "Dibrugarh", 27.4563, 94.9377, listOf("1", "2", "3")),
        Station("st_agtl", "AGTL", "Agartala", "Agartala", 23.7977, 91.2816, listOf("1", "2", "3"))
    )

    val trains: List<Train> = listOf(
        // Bengaluru & South Corridors
        Train(
            id = "12627",
            number = "12627",
            name = "KSR Bengaluru - New Delhi Karnataka Express",
            trainType = "Superfast",
            directionLabel = "Up (SBC → NDLS)",
            directionCode = "UP",
            coaches = listOf("A1", "A2", "B1", "B2", "B3", "B4", "S1", "S2", "S3", "S4"),
            stops = listOf(
                TrainStop("12627", "SBC", "KSR Bengaluru City", 1, "--", "19:20 IST"),
                TrainStop("12627", "YPR", "Yesvantpur Junction", 2, "19:33 IST", "19:35 IST"),
                TrainStop("12627", "SUR", "Solapur", 3, "07:15 IST", "07:20 IST"),
                TrainStop("12627", "BSL", "Bhusaval Junction", 4, "14:40 IST", "14:45 IST"),
                TrainStop("12627", "ET", "Itarsi Junction", 5, "18:55 IST", "19:05 IST"),
                TrainStop("12627", "BPL", "Bhopal Junction", 6, "20:55 IST", "21:00 IST"),
                TrainStop("12627", "VGLJ", "Virangana Lakshmibai Jhansi", 7, "00:35 IST", "00:43 IST"),
                TrainStop("12627", "AGC", "Agra Cantt", 8, "03:45 IST", "03:50 IST"),
                TrainStop("12627", "NDLS", "New Delhi", 9, "09:00 IST", "--")
            )
        ),
        Train(
            id = "12628",
            number = "12628",
            name = "New Delhi - KSR Bengaluru Karnataka Express",
            trainType = "Superfast",
            directionLabel = "Down (NDLS → SBC)",
            directionCode = "DN",
            coaches = listOf("A1", "A2", "B1", "B2", "B3", "B4", "S1", "S2", "S3", "S4"),
            stops = listOf(
                TrainStop("12628", "NDLS", "New Delhi", 1, "--", "20:20 IST"),
                TrainStop("12628", "AGC", "Agra Cantt", 2, "22:45 IST", "22:50 IST"),
                TrainStop("12628", "VGLJ", "Virangana Lakshmibai Jhansi", 3, "01:20 IST", "01:28 IST"),
                TrainStop("12628", "BPL", "Bhopal Junction", 4, "05:00 IST", "05:05 IST"),
                TrainStop("12628", "ET", "Itarsi Junction", 5, "06:45 IST", "06:55 IST"),
                TrainStop("12628", "BSL", "Bhusaval Junction", 6, "11:15 IST", "11:20 IST"),
                TrainStop("12628", "SUR", "Solapur", 7, "19:20 IST", "19:25 IST"),
                TrainStop("12628", "YPR", "Yesvantpur Junction", 8, "11:15 IST", "11:17 IST"),
                TrainStop("12628", "SBC", "KSR Bengaluru City", 9, "12:00 IST", "--")
            )
        ),
        Train(
            id = "22691",
            number = "22691",
            name = "KSR Bengaluru - Hazrat Nizamuddin Rajdhani",
            trainType = "Rajdhani",
            directionLabel = "Up (SBC → NZM)",
            directionCode = "UP",
            coaches = listOf("H1", "A1", "A2", "A3", "B1", "B2", "B3", "B4", "B5", "B6"),
            stops = listOf(
                TrainStop("22691", "SBC", "KSR Bengaluru City", 1, "--", "20:00 IST"),
                TrainStop("22691", "SC", "Secunderabad Junction", 2, "07:10 IST", "07:20 IST"),
                TrainStop("22691", "NGP", "Nagpur Junction", 3, "15:10 IST", "15:15 IST"),
                TrainStop("22691", "BPL", "Bhopal Junction", 4, "20:40 IST", "20:45 IST"),
                TrainStop("22691", "VGLJ", "Virangana Lakshmibai Jhansi", 5, "00:05 IST", "00:13 IST"),
                TrainStop("22691", "AGC", "Agra Cantt", 6, "02:55 IST", "02:57 IST"),
                TrainStop("22691", "NZM", "Hazrat Nizamuddin", 7, "05:30 IST", "--")
            )
        ),
        Train(
            id = "12657",
            number = "12657",
            name = "MGR Chennai Central - KSR Bengaluru Mail",
            trainType = "Mail/Express",
            directionLabel = "Up (MAS → SBC)",
            directionCode = "UP",
            coaches = listOf("H1", "A1", "B1", "B2", "B3", "S1", "S2", "S3", "S4", "S5"),
            stops = listOf(
                TrainStop("12657", "MAS", "Puratchi Thalaivar Dr. MGR Central", 1, "--", "22:50 IST"),
                TrainStop("12657", "KPD", "Katpadi Junction", 2, "00:43 IST", "00:45 IST"),
                TrainStop("12657", "BNC", "Bengaluru Cantt", 3, "03:48 IST", "03:50 IST"),
                TrainStop("12657", "SBC", "KSR Bengaluru City", 4, "04:35 IST", "--")
            )
        ),
        Train(
            id = "12658",
            number = "12658",
            name = "KSR Bengaluru - MGR Chennai Central Mail",
            trainType = "Mail/Express",
            directionLabel = "Down (SBC → MAS)",
            directionCode = "DN",
            coaches = listOf("H1", "A1", "B1", "B2", "B3", "S1", "S2", "S3", "S4", "S5"),
            stops = listOf(
                TrainStop("12658", "SBC", "KSR Bengaluru City", 1, "--", "22:40 IST"),
                TrainStop("12658", "BNC", "Bengaluru Cantt", 2, "22:50 IST", "22:52 IST"),
                TrainStop("12658", "KPD", "Katpadi Junction", 3, "01:58 IST", "02:00 IST"),
                TrainStop("12658", "MAS", "Puratchi Thalaivar Dr. MGR Central", 4, "04:30 IST", "--")
            )
        ),
        Train(
            id = "20607",
            number = "20607",
            name = "Chennai Central - Mysuru Vande Bharat Express",
            trainType = "Vande Bharat",
            directionLabel = "Up (MAS → MYS)",
            directionCode = "UP",
            coaches = listOf("E1", "E2", "C1", "C2", "C3", "C4", "C5", "C6"),
            stops = listOf(
                TrainStop("20607", "MAS", "Puratchi Thalaivar Dr. MGR Central", 1, "--", "05:50 IST"),
                TrainStop("20607", "KPD", "Katpadi Junction", 2, "07:13 IST", "07:15 IST"),
                TrainStop("20607", "SBC", "KSR Bengaluru City", 3, "10:15 IST", "10:20 IST"),
                TrainStop("20607", "MYS", "Mysuru Junction", 4, "12:20 IST", "--")
            )
        ),
        Train(
            id = "12027",
            number = "12027",
            name = "Chennai Central - KSR Bengaluru Shatabdi",
            trainType = "Shatabdi",
            directionLabel = "Up (MAS → SBC)",
            directionCode = "UP",
            coaches = listOf("E1", "C1", "C2", "C3", "C4", "C5", "C6"),
            stops = listOf(
                TrainStop("12027", "MAS", "Puratchi Thalaivar Dr. MGR Central", 1, "--", "17:25 IST"),
                TrainStop("12027", "KPD", "Katpadi Junction", 2, "19:03 IST", "19:05 IST"),
                TrainStop("12027", "BNC", "Bengaluru Cantt", 3, "21:55 IST", "21:57 IST"),
                TrainStop("12027", "SBC", "KSR Bengaluru City", 4, "22:25 IST", "--")
            )
        ),
        Train(
            id = "11301",
            number = "11301",
            name = "CSMT Mumbai - KSR Bengaluru Udyan Express",
            trainType = "Superfast",
            directionLabel = "Down (CSMT → SBC)",
            directionCode = "DN",
            coaches = listOf("A1", "B1", "B2", "B3", "S1", "S2", "S3", "S4", "S5"),
            stops = listOf(
                TrainStop("11301", "CSMT", "Chhatrapati Shivaji Maharaj Terminus", 1, "--", "08:10 IST"),
                TrainStop("11301", "TNA", "Thane", 2, "08:45 IST", "08:47 IST"),
                TrainStop("11301", "PUNE", "Pune Junction", 3, "11:35 IST", "11:40 IST"),
                TrainStop("11301", "SUR", "Solapur", 4, "15:25 IST", "15:30 IST"),
                TrainStop("11301", "SBC", "KSR Bengaluru City", 5, "05:35 IST", "--")
            )
        ),
        Train(
            id = "12296",
            number = "12296",
            name = "Patna/Danapur - SMVT Bengaluru Sanghamitra Express",
            trainType = "Superfast",
            directionLabel = "Down (PNBE → SMVB)",
            directionCode = "DN",
            coaches = listOf("A1", "B1", "B2", "B3", "B4", "S1", "S2", "S3", "S4"),
            stops = listOf(
                TrainStop("12296", "PNBE", "Patna Junction", 1, "--", "19:45 IST"),
                TrainStop("12296", "DDU", "Pt. Deen Dayal Upadhyaya Jn", 2, "23:10 IST", "23:20 IST"),
                TrainStop("12296", "PRYJ", "Prayagraj Junction", 3, "01:35 IST", "01:40 IST"),
                TrainStop("12296", "JBP", "Jabalpur Junction", 4, "07:45 IST", "07:55 IST"),
                TrainStop("12296", "ET", "Itarsi Junction", 5, "11:10 IST", "11:20 IST"),
                TrainStop("12296", "NGP", "Nagpur Junction", 6, "16:25 IST", "16:30 IST"),
                TrainStop("12296", "BZA", "Vijayawada Junction", 7, "04:05 IST", "04:15 IST"),
                TrainStop("12296", "KPD", "Katpadi Junction", 8, "12:15 IST", "12:20 IST"),
                TrainStop("12296", "SMVB", "SMVT Bengaluru", 9, "16:20 IST", "--")
            )
        ),
        Train(
            id = "12649",
            number = "12649",
            name = "Yesvantpur - Hazrat Nizamuddin Karnataka Sampark Kranti",
            trainType = "Sampark Kranti",
            directionLabel = "Up (YPR → NZM)",
            directionCode = "UP",
            coaches = listOf("A1", "B1", "B2", "B3", "S1", "S2", "S3", "S4"),
            stops = listOf(
                TrainStop("12649", "YPR", "Yesvantpur Junction", 1, "--", "13:50 IST"),
                TrainStop("12649", "UBL", "SSS Hubballi Junction", 2, "21:20 IST", "21:30 IST"),
                TrainStop("12649", "BGM", "Belagavi", 3, "00:10 IST", "00:12 IST"),
                TrainStop("12649", "PUNE", "Pune Junction", 4, "09:10 IST", "09:15 IST"),
                TrainStop("12649", "BPL", "Bhopal Junction", 5, "00:05 IST", "00:15 IST"),
                TrainStop("12649", "VGLJ", "Virangana Lakshmibai Jhansi", 6, "03:45 IST", "03:50 IST"),
                TrainStop("12649", "NZM", "Hazrat Nizamuddin", 7, "09:05 IST", "--")
            )
        ),
        Train(
            id = "16525",
            number = "16525",
            name = "Kanyakumari / Trivandrum - KSR Bengaluru Island Express",
            trainType = "Express",
            directionLabel = "Up (TVC → SBC)",
            directionCode = "UP",
            coaches = listOf("A1", "B1", "B2", "B3", "S1", "S2", "S3", "S4", "S5"),
            stops = listOf(
                TrainStop("16525", "TVC", "Thiruvananthapuram Central", 1, "--", "12:50 IST"),
                TrainStop("16525", "QLN", "Kollam Junction", 2, "13:55 IST", "13:58 IST"),
                TrainStop("16525", "ERS", "Ernakulam Junction South", 3, "16:35 IST", "16:40 IST"),
                TrainStop("16525", "SRR", "Shoranur Junction", 4, "19:30 IST", "19:35 IST"),
                TrainStop("16525", "CBE", "Coimbatore Junction", 5, "21:45 IST", "21:50 IST"),
                TrainStop("16525", "ED", "Erode Junction", 6, "23:45 IST", "23:55 IST"),
                TrainStop("16525", "SA", "Salem Junction", 7, "00:50 IST", "00:55 IST"),
                TrainStop("16525", "BNC", "Bengaluru Cantt", 8, "05:35 IST", "05:37 IST"),
                TrainStop("16525", "SBC", "KSR Bengaluru City", 9, "06:35 IST", "--")
            )
        ),
        Train(
            id = "12785",
            number = "12785",
            name = "Kacheguda - Mysuru Superfast Express",
            trainType = "Superfast",
            directionLabel = "Down (KCG → MYS)",
            directionCode = "DN",
            coaches = listOf("A1", "B1", "B2", "B3", "S1", "S2", "S3", "S4"),
            stops = listOf(
                TrainStop("12785", "KCG", "Kacheguda", 1, "--", "19:05 IST"),
                TrainStop("12785", "YPR", "Yesvantpur Junction", 2, "05:35 IST", "05:37 IST"),
                TrainStop("12785", "SBC", "KSR Bengaluru City", 3, "06:10 IST", "06:20 IST"),
                TrainStop("12785", "MYS", "Mysuru Junction", 4, "09:20 IST", "--")
            )
        ),
        Train(
            id = "12863",
            number = "12863",
            name = "Howrah - SMVT Bengaluru Superfast Express",
            trainType = "Superfast",
            directionLabel = "Down (HWH → SMVB)",
            directionCode = "DN",
            coaches = listOf("A1", "B1", "B2", "B3", "S1", "S2", "S3", "S4"),
            stops = listOf(
                TrainStop("12863", "HWH", "Howrah Junction", 1, "--", "23:05 IST"),
                TrainStop("12863", "KGP", "Kharagpur Junction", 2, "00:45 IST", "00:50 IST"),
                TrainStop("12863", "BBS", "Bhubaneswar", 3, "05:25 IST", "05:30 IST"),
                TrainStop("12863", "VSKP", "Visakhapatnam Junction", 4, "11:45 IST", "12:05 IST"),
                TrainStop("12863", "BZA", "Vijayawada Junction", 5, "17:45 IST", "17:55 IST"),
                TrainStop("12863", "KPD", "Katpadi Junction", 6, "02:35 IST", "02:40 IST"),
                TrainStop("12863", "SMVB", "SMVT Bengaluru", 7, "06:45 IST", "--")
            )
        ),

        // West, North & Central Trunk Corridors
        Train(
            id = "12951",
            number = "12951",
            name = "Mumbai Central - New Delhi Tejas Rajdhani",
            trainType = "Rajdhani",
            directionLabel = "Up (MMCT → NDLS)",
            directionCode = "UP",
            coaches = listOf("A1", "A2", "A3", "B1", "B2", "B3", "B4", "B5", "H1"),
            stops = listOf(
                TrainStop("12951", "MMCT", "Mumbai Central", 1, "--", "17:00 IST"),
                TrainStop("12951", "ST", "Surat", 2, "19:43 IST", "19:48 IST"),
                TrainStop("12951", "BRC", "Vadodara Junction", 3, "21:13 IST", "21:23 IST"),
                TrainStop("12951", "KOTA", "Kota Junction", 4, "03:15 IST", "03:25 IST"),
                TrainStop("12951", "NDLS", "New Delhi", 5, "08:32 IST", "--")
            )
        ),
        Train(
            id = "12952",
            number = "12952",
            name = "New Delhi - Mumbai Central Tejas Rajdhani",
            trainType = "Rajdhani",
            directionLabel = "Down (NDLS → MMCT)",
            directionCode = "DN",
            coaches = listOf("H1", "A1", "A2", "A3", "B1", "B2", "B3", "B4", "B5"),
            stops = listOf(
                TrainStop("12952", "NDLS", "New Delhi", 1, "--", "16:55 IST"),
                TrainStop("12952", "KOTA", "Kota Junction", 2, "21:30 IST", "21:40 IST"),
                TrainStop("12952", "BRC", "Vadodara Junction", 3, "03:40 IST", "03:50 IST"),
                TrainStop("12952", "ST", "Surat", 4, "05:13 IST", "05:18 IST"),
                TrainStop("12952", "MMCT", "Mumbai Central", 5, "08:35 IST", "--")
            )
        ),
        Train(
            id = "12002",
            number = "12002",
            name = "New Delhi - Rani Kamalapati Shatabdi",
            trainType = "Shatabdi",
            directionLabel = "Down (NDLS → RKMP)",
            directionCode = "DN",
            coaches = listOf("E1", "C1", "C2", "C3", "C4", "C5", "C6"),
            stops = listOf(
                TrainStop("12002", "NDLS", "New Delhi", 1, "--", "06:00 IST"),
                TrainStop("12002", "AGC", "Agra Cantt", 2, "07:50 IST", "07:55 IST"),
                TrainStop("12002", "GWL", "Gwalior Junction", 3, "09:08 IST", "09:11 IST"),
                TrainStop("12002", "VGLJ", "Virangana Lakshmibai Jhansi", 4, "10:40 IST", "10:45 IST"),
                TrainStop("12002", "BPL", "Bhopal Junction", 5, "13:55 IST", "14:00 IST"),
                TrainStop("12002", "RKMP", "Rani Kamalapati", 6, "14:25 IST", "--")
            )
        ),
        Train(
            id = "22436",
            number = "22436",
            name = "New Delhi - Varanasi Vande Bharat",
            trainType = "Vande Bharat",
            directionLabel = "Down (NDLS → BSB)",
            directionCode = "DN",
            coaches = listOf("E1", "E2", "C1", "C2", "C3", "C4", "C5", "C6", "C7"),
            stops = listOf(
                TrainStop("22436", "NDLS", "New Delhi", 1, "--", "06:00 IST"),
                TrainStop("22436", "CNB", "Kanpur Central", 2, "10:08 IST", "10:10 IST"),
                TrainStop("22436", "PRYJ", "Prayagraj Junction", 3, "12:08 IST", "12:10 IST"),
                TrainStop("22436", "BSB", "Varanasi Junction", 4, "14:00 IST", "--")
            )
        ),
        Train(
            id = "12301",
            number = "12301",
            name = "Howrah - New Delhi Rajdhani Express",
            trainType = "Rajdhani",
            directionLabel = "Up (HWH → NDLS)",
            directionCode = "UP",
            coaches = listOf("A1", "A2", "B1", "B2", "B3", "B4", "B5", "B6"),
            stops = listOf(
                TrainStop("12301", "HWH", "Howrah Junction", 1, "--", "16:50 IST"),
                TrainStop("12301", "DHN", "Dhanbad Junction", 2, "20:15 IST", "20:20 IST"),
                TrainStop("12301", "GAYA", "Gaya Junction", 3, "22:50 IST", "22:55 IST"),
                TrainStop("12301", "DDU", "Pt. Deen Dayal Upadhyaya Jn", 4, "01:35 IST", "01:45 IST"),
                TrainStop("12301", "PRYJ", "Prayagraj Junction", 5, "03:43 IST", "03:45 IST"),
                TrainStop("12301", "CNB", "Kanpur Central", 6, "05:50 IST", "05:55 IST"),
                TrainStop("12301", "NDLS", "New Delhi", 7, "10:05 IST", "--")
            )
        ),
        Train(
            id = "12621",
            number = "12621",
            name = "MGR Chennai Central - New Delhi Tamil Nadu Express",
            trainType = "Superfast",
            directionLabel = "Up (MAS → NDLS)",
            directionCode = "UP",
            coaches = listOf("A1", "B1", "B2", "B3", "S1", "S2", "S3", "S4", "S5"),
            stops = listOf(
                TrainStop("12621", "MAS", "Puratchi Thalaivar Dr. MGR Central", 1, "--", "22:00 IST"),
                TrainStop("12621", "BZA", "Vijayawada Junction", 2, "04:15 IST", "04:25 IST"),
                TrainStop("12621", "WL", "Warangal", 3, "07:30 IST", "07:35 IST"),
                TrainStop("12621", "NGP", "Nagpur Junction", 4, "13:55 IST", "14:00 IST"),
                TrainStop("12621", "BPL", "Bhopal Junction", 5, "19:50 IST", "19:55 IST"),
                TrainStop("12621", "VGLJ", "Virangana Lakshmibai Jhansi", 6, "23:45 IST", "23:53 IST"),
                TrainStop("12621", "AGC", "Agra Cantt", 7, "03:00 IST", "03:05 IST"),
                TrainStop("12621", "NDLS", "New Delhi", 8, "06:35 IST", "--")
            )
        ),
        Train(
            id = "12124",
            number = "12124",
            name = "Deccan Queen Express",
            trainType = "Superfast",
            directionLabel = "Up (PUNE → CSMT)",
            directionCode = "UP",
            coaches = listOf("EC1", "C1", "C2", "C3", "D1", "D2", "D3"),
            stops = listOf(
                TrainStop("12124", "PUNE", "Pune Junction", 1, "--", "07:15 IST"),
                TrainStop("12124", "CSMT", "Chhatrapati Shivaji Maharaj Terminus", 2, "10:25 IST", "--")
            )
        ),
        Train(
            id = "12723",
            number = "12723",
            name = "Hyderabad - New Delhi Telangana Express",
            trainType = "Superfast",
            directionLabel = "Up (HYB → NDLS)",
            directionCode = "UP",
            coaches = listOf("H1", "A1", "B1", "B2", "B3", "S1", "S2", "S3"),
            stops = listOf(
                TrainStop("12723", "HYB", "Hyderabad Deccan Nampally", 1, "--", "06:25 IST"),
                TrainStop("12723", "SC", "Secunderabad Junction", 2, "06:45 IST", "06:50 IST"),
                TrainStop("12723", "WL", "Warangal", 3, "08:50 IST", "08:55 IST"),
                TrainStop("12723", "NGP", "Nagpur Junction", 4, "14:55 IST", "15:00 IST"),
                TrainStop("12723", "BPL", "Bhopal Junction", 5, "21:20 IST", "21:25 IST"),
                TrainStop("12723", "VGLJ", "Virangana Lakshmibai Jhansi", 6, "01:20 IST", "01:28 IST"),
                TrainStop("12723", "AGC", "Agra Cantt", 7, "04:20 IST", "04:25 IST"),
                TrainStop("12723", "NDLS", "New Delhi", 8, "07:40 IST", "--")
            )
        ),
        Train(
            id = "12957",
            number = "12957",
            name = "Ahmedabad - New Delhi Swarna Jayanti Rajdhani",
            trainType = "Rajdhani",
            directionLabel = "Up (ADI → NDLS)",
            directionCode = "UP",
            coaches = listOf("H1", "A1", "A2", "B1", "B2", "B3", "B4"),
            stops = listOf(
                TrainStop("12957", "ADI", "Ahmedabad Junction", 1, "--", "19:05 IST"),
                TrainStop("12957", "AII", "Ajmer Junction", 2, "01:40 IST", "01:45 IST"),
                TrainStop("12957", "JP", "Jaipur Junction", 3, "03:40 IST", "03:45 IST"),
                TrainStop("12957", "NDLS", "New Delhi", 4, "08:30 IST", "--")
            )
        ),
        Train(
            id = "12424",
            number = "12424",
            name = "New Delhi - Dibrugarh Rajdhani Express",
            trainType = "Rajdhani",
            directionLabel = "Down (NDLS → DBRG)",
            directionCode = "DN",
            coaches = listOf("H1", "A1", "A2", "B1", "B2", "B3", "B4"),
            stops = listOf(
                TrainStop("12424", "NDLS", "New Delhi", 1, "--", "16:20 IST"),
                TrainStop("12424", "CNB", "Kanpur Central", 2, "21:02 IST", "21:07 IST"),
                TrainStop("12424", "DDU", "Pt. Deen Dayal Upadhyaya Jn", 3, "01:25 IST", "01:35 IST"),
                TrainStop("12424", "NJP", "New Jalpaiguri", 4, "13:05 IST", "13:15 IST"),
                TrainStop("12424", "GHY", "Guwahati", 5, "20:05 IST", "20:20 IST"),
                TrainStop("12424", "DBRG", "Dibrugarh", 6, "05:30 IST", "--")
            )
        ),
        Train(
            id = "12617",
            number = "12617",
            name = "Ernakulam - Hazrat Nizamuddin Mangala Lakshadweep Express",
            trainType = "Superfast",
            directionLabel = "Up (ERS → NZM)",
            directionCode = "UP",
            coaches = listOf("A1", "B1", "B2", "B3", "S1", "S2", "S3", "S4"),
            stops = listOf(
                TrainStop("12617", "ERS", "Ernakulam Junction South", 1, "--", "13:25 IST"),
                TrainStop("12617", "SRR", "Shoranur Junction", 2, "15:40 IST", "15:45 IST"),
                TrainStop("12617", "CLT", "Kozhikode", 3, "17:20 IST", "17:25 IST"),
                TrainStop("12617", "MAQ", "Mangaluru Central", 4, "21:55 IST", "22:05 IST"),
                TrainStop("12617", "MAO", "Madgaon Junction", 5, "03:00 IST", "03:10 IST"),
                TrainStop("12617", "PNVL", "Panvel Junction", 6, "13:20 IST", "13:25 IST"),
                TrainStop("12617", "NK", "Nashik Road", 7, "17:05 IST", "17:10 IST"),
                TrainStop("12617", "BSL", "Bhusaval Junction", 8, "20:35 IST", "20:40 IST"),
                TrainStop("12617", "ET", "Itarsi Junction", 9, "00:45 IST", "00:55 IST"),
                TrainStop("12617", "BPL", "Bhopal Junction", 10, "02:35 IST", "02:40 IST"),
                TrainStop("12617", "AGC", "Agra Cantt", 11, "09:40 IST", "09:45 IST"),
                TrainStop("12617", "NZM", "Hazrat Nizamuddin", 12, "13:25 IST", "--")
            )
        ),
        Train(
            id = "12005",
            number = "12005",
            name = "New Delhi - Chandigarh Kalka Shatabdi",
            trainType = "Shatabdi",
            directionLabel = "Up (NDLS → CDG)",
            directionCode = "UP",
            coaches = listOf("E1", "C1", "C2", "C3", "C4", "C5"),
            stops = listOf(
                TrainStop("12005", "NDLS", "New Delhi", 1, "--", "17:15 IST"),
                TrainStop("12005", "UMB", "Ambala Cantt Junction", 2, "19:48 IST", "19:53 IST"),
                TrainStop("12005", "CDG", "Chandigarh Junction", 3, "20:30 IST", "--")
            )
        ),
        Train(
            id = "12013",
            number = "12013",
            name = "New Delhi - Amritsar Shatabdi Express",
            trainType = "Shatabdi",
            directionLabel = "Up (NDLS → ASR)",
            directionCode = "UP",
            coaches = listOf("E1", "C1", "C2", "C3", "C4", "C5"),
            stops = listOf(
                TrainStop("12013", "NDLS", "New Delhi", 1, "--", "16:30 IST"),
                TrainStop("12013", "UMB", "Ambala Cantt Junction", 2, "18:55 IST", "18:58 IST"),
                TrainStop("12013", "LDH", "Ludhiana Junction", 3, "20:16 IST", "20:20 IST"),
                TrainStop("12013", "ASR", "Amritsar Junction", 4, "22:30 IST", "--")
            )
        ),
        Train(
            id = "22439",
            number = "22439",
            name = "New Delhi - Katra Vande Bharat Express",
            trainType = "Vande Bharat",
            directionLabel = "Up (NDLS → SVDK)",
            directionCode = "UP",
            coaches = listOf("E1", "E2", "C1", "C2", "C3", "C4", "C5"),
            stops = listOf(
                TrainStop("22439", "NDLS", "New Delhi", 1, "--", "06:00 IST"),
                TrainStop("22439", "UMB", "Ambala Cantt Junction", 2, "08:10 IST", "08:12 IST"),
                TrainStop("22439", "LDH", "Ludhiana Junction", 3, "09:19 IST", "09:21 IST"),
                TrainStop("22439", "JAT", "Jammu Tawi", 4, "12:38 IST", "12:40 IST"),
                TrainStop("22439", "SVDK", "Shri Mata Vaishno Devi Katra", 5, "14:00 IST", "--")
            )
        ),
        Train(
            id = "12801",
            number = "12801",
            name = "Puri - New Delhi Purushottam Express",
            trainType = "Superfast",
            directionLabel = "Up (PURI → NDLS)",
            directionCode = "UP",
            coaches = listOf("A1", "B1", "B2", "B3", "S1", "S2", "S3", "S4"),
            stops = listOf(
                TrainStop("12801", "PURI", "Puri", 1, "--", "21:55 IST"),
                TrainStop("12801", "BBS", "Bhubaneswar", 2, "23:05 IST", "23:10 IST"),
                TrainStop("12801", "TATA", "Tatanagar Junction", 3, "06:25 IST", "06:35 IST"),
                TrainStop("12801", "GAYA", "Gaya Junction", 4, "13:35 IST", "13:40 IST"),
                TrainStop("12801", "DDU", "Pt. Deen Dayal Upadhyaya Jn", 5, "16:30 IST", "16:40 IST"),
                TrainStop("12801", "PRYJ", "Prayagraj Junction", 6, "19:20 IST", "19:30 IST"),
                TrainStop("12801", "CNB", "Kanpur Central", 7, "22:00 IST", "22:05 IST"),
                TrainStop("12801", "NDLS", "New Delhi", 8, "04:00 IST", "--")
            )
        ),
        Train(
            id = "12229",
            number = "12229",
            name = "Lucknow - New Delhi Lucknow Mail",
            trainType = "Superfast",
            directionLabel = "Up (LKO → NDLS)",
            directionCode = "UP",
            coaches = listOf("H1", "A1", "B1", "B2", "B3", "S1", "S2", "S3"),
            stops = listOf(
                TrainStop("12229", "LKO", "Lucknow Charbagh NR", 1, "--", "22:00 IST"),
                TrainStop("12229", "NDLS", "New Delhi", 2, "06:55 IST", "--")
            )
        ),
        Train(
            id = "12979",
            number = "12979",
            name = "Bandra Terminus - Jaipur Superfast Express",
            trainType = "Superfast",
            directionLabel = "Up (BDTS → JP)",
            directionCode = "UP",
            coaches = listOf("A1", "B1", "B2", "B3", "S1", "S2", "S3", "S4"),
            stops = listOf(
                TrainStop("12979", "BDTS", "Bandra Terminus", 1, "--", "17:05 IST"),
                TrainStop("12979", "ST", "Surat", 2, "20:25 IST", "20:30 IST"),
                TrainStop("12979", "BRC", "Vadodara Junction", 3, "22:10 IST", "22:20 IST"),
                TrainStop("12979", "KOTA", "Kota Junction", 4, "06:00 IST", "06:10 IST"),
                TrainStop("12979", "SWM", "Sawai Madhopur Junction", 5, "07:20 IST", "07:25 IST"),
                TrainStop("12979", "JP", "Jaipur Junction", 6, "09:40 IST", "--")
            )
        ),
        Train(
            id = "12834",
            number = "12834",
            name = "Howrah - Ahmedabad Superfast Express",
            trainType = "Superfast",
            directionLabel = "Down (HWH → ADI)",
            directionCode = "DN",
            coaches = listOf("A1", "B1", "B2", "S1", "S2", "S3", "S4"),
            stops = listOf(
                TrainStop("12834", "HWH", "Howrah Junction", 1, "--", "23:40 IST"),
                TrainStop("12834", "KGP", "Kharagpur Junction", 2, "01:25 IST", "01:30 IST"),
                TrainStop("12834", "TATA", "Tatanagar Junction", 3, "03:35 IST", "03:45 IST"),
                TrainStop("12834", "BSP", "Bilaspur Junction", 4, "11:45 IST", "12:00 IST"),
                TrainStop("12834", "R", "Raipur Junction", 5, "13:35 IST", "13:45 IST"),
                TrainStop("12834", "NGP", "Nagpur Junction", 6, "19:00 IST", "19:10 IST"),
                TrainStop("12834", "BSL", "Bhusaval Junction", 7, "00:35 IST", "00:40 IST"),
                TrainStop("12834", "ST", "Surat", 8, "07:35 IST", "07:45 IST"),
                TrainStop("12834", "BRC", "Vadodara Junction", 9, "09:45 IST", "09:50 IST"),
                TrainStop("12834", "ADI", "Ahmedabad Junction", 10, "12:05 IST", "--")
            )
        )
    )

    fun findStation(code: String): Station? =
        stations.firstOrNull { it.code.equals(code, ignoreCase = true) }

    fun findTrain(trainId: String): Train? =
        trains.firstOrNull { it.id == trainId || it.number == trainId }

    fun trainsAtStation(stationCode: String): List<Train> =
        trains.filter { train ->
            train.stops.any { it.stationCode.equals(stationCode, ignoreCase = true) }
        }

    /**
     * Derives explicit zero-based dayOffset (0, 1, 2...) for every stop on an ordered timetable,
     * handling overnight midnight crossings and multi-day (>24h / >48h) trunk routes cleanly.
     */
    fun stopsWithDayOffsets(train: Train): List<TrainStop> {
        val ordered = train.stops.sortedBy { it.stopSequence }
        var dayOffset = 0
        var prevMinutes = -1
        return ordered.map { stop ->
            val arrMins = parseIstMinutes(stop.scheduledArrivalIst)
            val depMins = parseIstMinutes(stop.scheduledDepartureIst)
            val firstTime = arrMins ?: depMins
            if (firstTime != null && prevMinutes >= 0 && firstTime < prevMinutes) {
                dayOffset++
            }
            val assignedDayOffset = maxOf(stop.dayOffset, dayOffset)
            if (arrMins != null) prevMinutes = arrMins
            if (depMins != null) {
                if (prevMinutes >= 0 && depMins < prevMinutes) {
                    dayOffset++
                }
                prevMinutes = depMins
            }
            stop.copy(dayOffset = assignedDayOffset)
        }
    }

    fun stopEpochMillisIst(
        originServiceDate: String,
        stop: TrainStop,
        preferDeparture: Boolean = true
    ): Long? {
        val dayStartMs = TimeUtils.parseServiceDateStartMillisIst(originServiceDate) ?: return null
        val targetLabel = if (preferDeparture) {
            stop.scheduledDepartureIst.takeIf { it != "--" }
                ?: stop.scheduledArrivalIst.takeIf { it != "--" }
        } else {
            stop.scheduledArrivalIst.takeIf { it != "--" }
                ?: stop.scheduledDepartureIst.takeIf { it != "--" }
        } ?: return null
        val mins = parseIstMinutes(targetLabel) ?: return null
        return dayStartMs + (stop.dayOffset * 24L * 60L + mins) * 60_000L
    }

    /**
     * Non-wrapping IST timetable timing label.
     * Eliminates modulo-24h wraparound bugs (e.g. missed 06:00 checked at 14:00 never shows "in 16h").
     */
    fun scheduleCountdownLabel(
        scheduledArrivalIst: String,
        scheduledDepartureIst: String,
        nowMillis: Long = System.currentTimeMillis(),
        originServiceDate: String = TimeUtils.istServiceDate(0, nowMillis),
        dayOffset: Int = 0
    ): String {
        val preferDeparture = scheduledDepartureIst != "--"
        val targetLabel = scheduledDepartureIst.takeIf { it != "--" }
            ?: scheduledArrivalIst.takeIf { it != "--" }
            ?: return "Scheduled"
        val targetMins = parseIstMinutes(targetLabel) ?: return targetLabel
        val dayStartMs = TimeUtils.parseServiceDateStartMillisIst(originServiceDate)
        val targetMs = if (dayStartMs != null) {
            dayStartMs + (dayOffset * 24L * 60L + targetMins) * 60_000L
        } else {
            val cal = Calendar.getInstance(TimeUtils.IST_TIMEZONE).apply { time = Date(nowMillis) }
            val nowMins = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
            nowMillis + (targetMins - nowMins) * 60_000L
        }

        val diffMins = ((targetMs - nowMillis) / 60_000L).toInt()
        val pastAction = if (preferDeparture) "Departed" else "Arrived"
        val futureAction = if (preferDeparture) "Departs" else "Arrives"
        return when {
            diffMins == 0 -> "$futureAction now ($targetLabel)"
            diffMins < 0 -> {
                val elapsed = -diffMins
                val hrs = elapsed / 60
                val mins = elapsed % 60
                if (hrs > 0) "$pastAction $targetLabel • ${hrs}h ${mins}m ago"
                else "$pastAction $targetLabel • ${mins}m ago"
            }
            else -> {
                val hrs = diffMins / 60
                val mins = diffMins % 60
                if (hrs > 0) "$futureAction $targetLabel • in ${hrs}h ${mins}m"
                else "$futureAction $targetLabel • in ${mins}m"
            }
        }
    }

    /**
     * Discovers train runs operating across India right now or starting soon across
     * yesterday/day-before-yesterday overnight runs, today, and tomorrow.
     */
    fun discoverTrainRunsForDateWindow(
        query: String = "",
        nowMillis: Long = System.currentTimeMillis(),
        liveStatusesByRunId: Map<String, TrainRunningStatus> = emptyMap(),
        includeUpcomingTomorrow: Boolean = false
    ): List<TrainRunScheduleOption> {
        val q = query.trim().lowercase()
        val matchingTrains = if (q.isBlank()) {
            trains
        } else {
            trains.filter { tr ->
                tr.number.lowercase().contains(q) ||
                    tr.name.lowercase().contains(q) ||
                    tr.directionLabel.lowercase().contains(q) ||
                    tr.stops.any { st ->
                        val stationCity = findStation(st.stationCode)?.city.orEmpty().lowercase()
                        st.stationCode.lowercase().contains(q) ||
                            st.stationName.lowercase().contains(q) ||
                            stationCity.contains(q)
                    }
            }
        }

        val todayIst = TimeUtils.istServiceDate(0, nowMillis)
        val candidateOffsets = if (includeUpcomingTomorrow) listOf(-2, -1, 0, 1) else listOf(-2, -1, 0)
        val results = mutableListOf<TrainRunScheduleOption>()

        for (train in matchingTrains) {
            val orderedStops = stopsWithDayOffsets(train)
            val firstStop = orderedStops.firstOrNull() ?: continue
            val lastStop = orderedStops.lastOrNull() ?: continue

            for (offset in candidateOffsets) {
                val originDate = TimeUtils.istServiceDate(offset, nowMillis)
                val firstDepMs = stopEpochMillisIst(originDate, firstStop, preferDeparture = true) ?: continue
                val lastArrMs = stopEpochMillisIst(originDate, lastStop, preferDeparture = false) ?: continue
                val runId = TrainRun.buildId(train.id, originDate, train.directionCode)
                val live = liveStatusesByRunId[runId]
                val effectiveLive = live?.effectiveState(nowMillis)

                val windowState = when {
                    effectiveLive == LiveDataState.CANCELLED -> RunWindowState.CANCELLED
                    effectiveLive == LiveDataState.DIVERTED -> RunWindowState.DIVERTED
                    live != null && live.isVerifiedArrivalAt(lastStop.stationCode) -> RunWindowState.ARRIVED_COMPLETED
                    offset < 0 && nowMillis in firstDepMs..lastArrMs -> RunWindowState.STARTED_EARLIER_RUNNING
                    offset < 0 && live != null && effectiveLive == LiveDataState.LIVE && !live.isVerifiedArrival ->
                        RunWindowState.STARTED_EARLIER_RUNNING
                    offset < 0 && nowMillis > lastArrMs -> continue // Already finished older run
                    offset < 0 -> continue
                    offset == 0 && nowMillis < firstDepMs -> RunWindowState.DEPARTING_TODAY
                    offset == 0 && nowMillis in firstDepMs..lastArrMs -> RunWindowState.ALREADY_DEPARTED_TODAY
                    offset == 0 && nowMillis > lastArrMs -> RunWindowState.ARRIVED_COMPLETED
                    else -> RunWindowState.UPCOMING_LATER
                }

                val summary = when (windowState) {
                    RunWindowState.STARTED_EARLIER_RUNNING ->
                        "Started ${TimeUtils.formatServiceDateDisplayIst(originDate, nowMillis)} • In transit on Day ${lastStop.dayOffset + 1}"
                    RunWindowState.DEPARTING_TODAY ->
                        scheduleCountdownLabel(
                            scheduledArrivalIst = firstStop.scheduledArrivalIst,
                            scheduledDepartureIst = firstStop.scheduledDepartureIst,
                            nowMillis = nowMillis,
                            originServiceDate = originDate,
                            dayOffset = firstStop.dayOffset
                        )
                    RunWindowState.ALREADY_DEPARTED_TODAY ->
                        "Departed ${firstStop.stationCode} at ${firstStop.scheduledDepartureIst} • Running (${originDate})"
                    RunWindowState.UPCOMING_LATER ->
                        "Starts ${TimeUtils.formatServiceDateDisplayIst(originDate, nowMillis)} at ${firstStop.scheduledDepartureIst}"
                    RunWindowState.CANCELLED -> live?.summary ?: "Train cancelled for $originDate"
                    RunWindowState.DIVERTED -> live?.summary ?: "Train diverted for $originDate"
                    RunWindowState.ARRIVED_COMPLETED ->
                        if (live?.isVerifiedArrival == true) "Verified arrival at ${lastStop.stationCode}"
                        else "Scheduled arrival passed (Manual verification required)"
                }

                results.add(
                    TrainRunScheduleOption(
                        train = train.copy(stops = orderedStops),
                        originServiceDate = originDate,
                        trainRunId = runId,
                        windowState = windowState,
                        timingSummary = summary,
                        firstDepartureMillis = firstDepMs,
                        lastArrivalMillis = lastArrMs
                    )
                )
            }
        }

        val priorityOrder = mapOf(
            RunWindowState.STARTED_EARLIER_RUNNING to 0,
            RunWindowState.ALREADY_DEPARTED_TODAY to 1,
            RunWindowState.DEPARTING_TODAY to 2,
            RunWindowState.DIVERTED to 3,
            RunWindowState.UPCOMING_LATER to 4,
            RunWindowState.CANCELLED to 5,
            RunWindowState.ARRIVED_COMPLETED to 6
        )
        return results.sortedWith(
            compareBy<TrainRunScheduleOption> { priorityOrder[it.windowState] ?: 99 }
                .thenBy { it.firstDepartureMillis }
                .thenBy { it.train.number }
        )
    }

    fun buildTrainRun(train: Train, serviceDate: String): TrainRun =
        TrainRun(
            trainRunId = TrainRun.buildId(train.id, serviceDate, train.directionCode),
            trainId = train.id,
            trainNumber = train.number,
            trainName = train.name,
            serviceDate = serviceDate,
            directionCode = train.directionCode,
            directionLabel = train.directionLabel
        )

    fun trainsBetween(boardingCode: String, destinationCode: String): List<Train> {
        if (boardingCode.isBlank() || destinationCode.isBlank()) return trains
        val matching = trains.filter { train ->
            val bIdx = train.stops.indexOfFirst { it.stationCode == boardingCode }
            val dIdx = train.stops.indexOfFirst { it.stationCode == destinationCode }
            bIdx >= 0 && dIdx > bIdx
        }
        return matching.ifEmpty { trains }
    }

    private fun parseIstMinutes(label: String): Int? {
        val match = Regex("(\\d{1,2}):(\\d{2})").find(label) ?: return null
        val h = match.groupValues[1].toIntOrNull() ?: return null
        val m = match.groupValues[2].toIntOrNull() ?: return null
        return if (h in 0..23 && m in 0..59) h * 60 + m else null
    }

    /**
     * Computes exact scheduled destination arrival epoch in IST using deterministic multi-day offsets.
     * Informational only — NEVER used to auto-terminate an active user journey.
     */
    fun estimateScheduledDestinationArrivalMillis(
        trainId: String,
        serviceDate: String,
        destinationSeq: Int
    ): Long? {
        val train = findTrain(trainId) ?: return null
        val ordered = stopsWithDayOffsets(train)
        val stop = ordered.firstOrNull { it.stopSequence == destinationSeq } ?: ordered.lastOrNull() ?: return null
        return stopEpochMillisIst(serviceDate, stop, preferDeparture = false)
    }

    /**
     * Advisory UI helper indicating whether the passenger's scheduled destination arrival time
     * has elapsed (useful to surface a gentle manual checkout banner, without forcing checkout).
     */
    fun isScheduledArrivalPassed(
        account: UserAccount,
        nowMillis: Long = System.currentTimeMillis()
    ): Boolean {
        if (!account.hasActiveTrain()) return false
        val schedEndMs = estimateScheduledDestinationArrivalMillis(
            trainId = account.activeTrainId,
            serviceDate = account.activeServiceDate,
            destinationSeq = account.activeDestinationSeq
        ) ?: return false
        return nowMillis > schedEndMs
    }

    /**
     * Auto-completion ONLY happens upon authoritative verified live destination arrival.
     * Delayed trains, offline mode, and unverified provider snapshots stay ACTIVE until
     * confirmed live arrival or explicit passenger checkout.
     */
    fun isConfirmedArrivalForJourney(
        account: UserAccount,
        runningStatus: TrainRunningStatus?
    ): Boolean {
        if (!account.hasActiveTrain() || runningStatus == null) return false
        if (account.activeTrainRunId.isNotBlank() &&
            runningStatus.trainRunId.isNotBlank() &&
            account.activeTrainRunId != runningStatus.trainRunId
        ) {
            return false
        }
        val destCode = findTrain(account.activeTrainId)
            ?.stops
            ?.firstOrNull { it.stopSequence == account.activeDestinationSeq }
            ?.stationCode
        return runningStatus.isVerifiedArrivalAt(destCode)
    }
}

