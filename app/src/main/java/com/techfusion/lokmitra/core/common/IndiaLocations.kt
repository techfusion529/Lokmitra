package com.techfusion.lokmitra.core.common

/**
 * Curated Indian States, Union Territories, and Districts for cascading profile dropdowns.
 */
object IndiaLocations {

    val stateDistrictMap: Map<String, List<String>> = linkedMapOf(
        "Andaman and Nicobar Islands" to listOf("Nicobar", "North and Middle Andaman", "South Andaman"),
        "Andhra Pradesh" to listOf(
            "Anantapur", "Chittoor", "East Godavari", "Guntur", "Kadapa",
            "Krishna", "Kurnool", "Nellore", "Prakasam", "Srikakulam",
            "Tirupati", "Visakhapatnam", "Vizianagaram", "West Godavari"
        ),
        "Arunachal Pradesh" to listOf("Changlang", "East Siang", "Itanagar", "Lohit", "Papum Pare", "Tawang", "West Kameng"),
        "Assam" to listOf("Cachar", "Dibrugarh", "Jorhat", "Kamrup", "Kamrup Metropolitan", "Nagaon", "Silchar", "Sonitpur", "Tinsukia"),
        "Bihar" to listOf(
            "Araria", "Aurangabad", "Begusarai", "Bhagalpur", "Bhojpur",
            "Darbhanga", "Gaya", "Gopalganj", "Katihar", "Madhubani",
            "Munger", "Muzaffarpur", "Nalanda", "Patna", "Purnia",
            "Rohtas", "Saharsa", "Samastipur", "Saran", "Vaishali"
        ),
        "Chandigarh" to listOf("Chandigarh"),
        "Chhattisgarh" to listOf("Bilaspur", "Durg", "Jagdalpur", "Korba", "Raigarh", "Raipur", "Rajnandgaon"),
        "Dadra and Nagar Haveli and Daman and Diu" to listOf("Dadra and Nagar Haveli", "Daman", "Diu"),
        "Delhi" to listOf(
            "Central Delhi", "East Delhi", "New Delhi", "North Delhi",
            "North East Delhi", "North West Delhi", "Shahdara",
            "South Delhi", "South East Delhi", "South West Delhi", "West Delhi"
        ),
        "Goa" to listOf("North Goa", "South Goa"),
        "Gujarat" to listOf(
            "Ahmedabad", "Anand", "Bharuch", "Bhavnagar", "Gandhinagar",
            "Jamnagar", "Junagadh", "Kutch", "Mehsana", "Navsari",
            "Rajkot", "Surat", "Vadodara", "Valsad"
        ),
        "Haryana" to listOf(
            "Ambala", "Faridabad", "Gurugram", "Hisar", "Karnal",
            "Kurukshetra", "Panipat", "Rohtak", "Sonipat", "Yamunanagar"
        ),
        "Himachal Pradesh" to listOf("Bilaspur", "Chamba", "Hamirpur", "Kangra", "Kullu", "Mandi", "Shimla", "Solan", "Una"),
        "Jammu and Kashmir" to listOf("Anantnag", "Baramulla", "Budgam", "Jammu", "Kathua", "Pulwama", "Srinagar", "Udhampur"),
        "Jharkhand" to listOf("Bokaro", "Deoghar", "Dhanbad", "East Singhbhum", "Giridih", "Hazaribagh", "Jamshedpur", "Ranchi"),
        "Karnataka" to listOf(
            "Bagalkot", "Ballari", "Belagavi", "Bengaluru Rural", "Bengaluru Urban",
            "Bidar", "Dakshina Kannada", "Davanagere", "Dharwad", "Kalaburagi",
            "Mandya", "Mysuru", "Shivamogga", "Tumakuru", "Udupi", "Vijayapura"
        ),
        "Kerala" to listOf(
            "Alappuzha", "Ernakulam", "Idukki", "Kannur", "Kasaragod",
            "Kollam", "Kottayam", "Kozhikode", "Malappuram", "Palakkad",
            "Pathanamthitta", "Thiruvananthapuram", "Thrissur", "Wayanad"
        ),
        "Ladakh" to listOf("Kargil", "Leh"),
        "Lakshadweep" to listOf("Lakshadweep"),
        "Madhya Pradesh" to listOf(
            "Bhopal", "Chhindwara", "Dewas", "Gwalior", "Indore",
            "Jabalpur", "Katni", "Rewa", "Sagar", "Satna", "Ujjain"
        ),
        "Maharashtra" to listOf(
            "Ahmednagar", "Akola", "Amravati", "Chhatrapati Sambhajinagar", "Jalgaon",
            "Kolhapur", "Latur", "Mumbai City", "Mumbai Suburban", "Nagpur",
            "Nanded", "Nashik", "Palghar", "Pune", "Raigad",
            "Sangli", "Satara", "Solapur", "Thane"
        ),
        "Manipur" to listOf("Bishnupur", "Churachandpur", "Imphal East", "Imphal West", "Thoubal"),
        "Meghalaya" to listOf("East Khasi Hills", "Ri-Bhoi", "West Garo Hills", "West Jaintia Hills"),
        "Mizoram" to listOf("Aizawl", "Champhai", "Kolasib", "Lunglei"),
        "Nagaland" to listOf("Dimapur", "Kohima", "Mokokchung", "Mon"),
        "Odisha" to listOf(
            "Balasore", "Berhampur", "Bhadrak", "Cuttack", "Ganjam",
            "Khordha", "Mayurbhanj", "Puri", "Rourkela", "Sambalpur"
        ),
        "Puducherry" to listOf("Karaikal", "Mahe", "Puducherry", "Yanam"),
        "Punjab" to listOf(
            "Amritsar", "Bathinda", "Hoshiarpur", "Jalandhar", "Ludhiana",
            "Moga", "Mohali", "Pathankot", "Patiala", "Sangrur"
        ),
        "Rajasthan" to listOf(
            "Ajmer", "Alwar", "Bikaner", "Bhilwara", "Jaipur",
            "Jodhpur", "Kota", "Pali", "Sikar", "Udaipur"
        ),
        "Sikkim" to listOf("Gangtok", "Gyalshing", "Mangan", "Namchi"),
        "Tamil Nadu" to listOf(
            "Chennai", "Coimbatore", "Cuddalore", "Dindigul", "Erode",
            "Kancheepuram", "Kanniyakumari", "Madurai", "Salem", "Thanjavur",
            "Thoothukudi", "Tiruchirappalli", "Tirunelveli", "Tiruppur", "Vellore"
        ),
        "Telangana" to listOf(
            "Adilabad", "Hyderabad", "Karimnagar", "Khammam", "Mahabubnagar",
            "Medchal-Malkajgiri", "Nalgonda", "Nizamabad", "Rangareddy", "Warangal"
        ),
        "Tripura" to listOf("Dhalai", "Gomati", "North Tripura", "South Tripura", "West Tripura"),
        "Uttar Pradesh" to listOf(
            "Agra", "Aligarh", "Amethi", "Ayodhya", "Azamgarh",
            "Bareilly", "Basti", "Gautam Buddha Nagar", "Ghaziabad", "Gorakhpur",
            "Jhansi", "Kanpur Nagar", "Lucknow", "Mathura", "Meerut",
            "Mirzapur", "Moradabad", "Muzaffarnagar", "Prayagraj", "Saharanpur",
            "Sultanpur", "Varanasi"
        ),
        "Uttarakhand" to listOf("Almora", "Chamoli", "Dehradun", "Haridwar", "Nainital", "Pauri Garhwal", "Udham Singh Nagar"),
        "West Bengal" to listOf(
            "Bankura", "Bardhaman", "Birbhum", "Cooch Behar", "Darjeeling",
            "Hooghly", "Howrah", "Jalpaiguri", "Kolkata", "Malda",
            "Murshidabad", "Nadia", "North 24 Parganas", "Paschim Medinipur", "South 24 Parganas"
        )
    )

    val states: List<String> = stateDistrictMap.keys.toList()

    fun districtsFor(state: String): List<String> {
        val canonicalState = normalizeState(state)
        return stateDistrictMap[canonicalState] ?: listOf("District")
    }

    fun normalizeState(rawState: String): String {
        val trimmed = rawState.trim()
        if (trimmed in stateDistrictMap) return trimmed
        return when (trimmed) {
            "उत्तर प्रदेश" -> "Uttar Pradesh"
            else -> states.firstOrNull { it.equals(trimmed, ignoreCase = true) } ?: "Uttar Pradesh"
        }
    }

    fun normalizeDistrict(rawDistrict: String, state: String): String {
        val districts = districtsFor(state)
        val trimmed = rawDistrict.trim()
        if (trimmed in districts) return trimmed
        if (trimmed == "वाराणसी" && "Varanasi" in districts) return "Varanasi"
        return districts.firstOrNull { it.equals(trimmed, ignoreCase = true) } ?: districts.first()
    }
}
