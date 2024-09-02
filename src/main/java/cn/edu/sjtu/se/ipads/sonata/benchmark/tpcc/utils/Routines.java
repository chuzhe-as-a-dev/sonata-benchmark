package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.utils;


import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.dtos.Customer;

import java.sql.SQLException;
import java.util.Random;
import java.util.concurrent.ThreadLocalRandom;

public class Routines {

    public static boolean atPg(int warehouseId, int numWarehouses, int pgPercentage) {
        return warehouseId <= (pgPercentage / 100.0 * numWarehouses);
    }

    public static class RandomGenerator extends java.util.Random {
        static final long serialVersionUID = 0;

        /**
         * Constructor
         *
         * @param seed
         */
        public RandomGenerator(int seed) {
            super(seed);
        }

        /**
         * Returns a random int value between minimum and maximum (inclusive)
         *
         * @param minimum
         * @param maximum
         * @returns a int in the range [minimum, maximum]. Note that this is inclusive.
         */
        public int number(int minimum, int maximum) {

            int range_size = maximum - minimum + 1;
            int value = this.nextInt(range_size);
            value += minimum;

            return value;
        }

        /**
         * Returns a random long value between minimum and maximum (inclusive)
         *
         * @param minimum
         * @param maximum
         * @return
         */
        public long number(long minimum, long maximum) {

            long range_size = (maximum - minimum) + 1;

            // error checking and 2^x checking removed for simplicity.
            long bits, val;
            do {
                bits = (this.nextLong() << 1) >>> 1;
                val = bits % range_size;
            } while (bits - val + range_size < 0L);
            val += minimum;

            return val;
        }

        /**
         * @param decimal_places
         * @param minimum
         * @param maximum
         * @return
         */
        public double fixedPoint(int decimal_places, double minimum, double maximum) {

            int multiplier = 1;
            for (int i = 0; i < decimal_places; ++i) {
                multiplier *= 10;
            }

            int int_min = (int) (minimum * multiplier + 0.5);
            int int_max = (int) (maximum * multiplier + 0.5);

            return (double) this.number(int_min, int_max) / (double) multiplier;
        }

        /**
         * @returns a random alphabetic string with length in range [minimum_length, maximum_length].
         */
        public String astring(int minimum_length, int maximum_length) {
            return randomString(minimum_length, maximum_length, 'a', 26);
        }

        /**
         * @returns a random numeric string with length in range [minimum_length, maximum_length].
         */
        public String nstring(int minimum_length, int maximum_length) {
            return randomString(minimum_length, maximum_length, '0', 10);
        }

        /**
         * @param minimum_length
         * @param maximum_length
         * @param base
         * @param numCharacters
         * @return
         */
        private String randomString(int minimum_length, int maximum_length, char base, int numCharacters) {
            int length = number(minimum_length, maximum_length);
            byte baseByte = (byte) base;
            byte[] bytes = new byte[length];
            for (int i = 0; i < length; ++i) {
                bytes[i] = (byte) (baseByte + number(0, numCharacters - 1));
            }
            return new String(bytes);
        }
    }

    /**
     * Creates a Customer object from the current row in the given ResultSet. The caller is
     * responsible for closing the ResultSet.
     *
     * @param rs an open ResultSet positioned to the desired row
     * @return the newly created Customer object
     * @throws SQLException for problems getting data from row
     */
//    public static Customer newCustomerFromResults(ResultSet rs) throws SQLException {
//        Customer c = new Customer();
//        // TODO: Use column indices: probably faster?
//        c.c_first = rs.getString("c_first");
//        c.c_middle = rs.getString("c_middle");
//        c.c_street_1 = rs.getString("c_street_1");
//        c.c_street_2 = rs.getString("c_street_2");
//        c.c_city = rs.getString("c_city");
//        c.c_state = rs.getString("c_state");
//        c.c_zip = rs.getString("c_zip");
//        c.c_phone = rs.getString("c_phone");
//        c.c_credit = rs.getString("c_credit");
//        c.c_credit_lim = rs.getFloat("c_credit_lim");
//        c.c_discount = rs.getFloat("c_discount");
//        c.c_balance = rs.getFloat("c_balance");
//        c.c_ytd_payment = rs.getFloat("c_ytd_payment");
//        c.c_payment_cnt = rs.getInt("c_payment_cnt");
//        c.c_since = rs.getTimestamp("c_since");
//        return c;
//    }

    private static final RandomGenerator ran = new RandomGenerator(0);

    public static String randomStr(int strLen) {
        if (strLen > 1) {
            return ran.astring(strLen - 1, strLen - 1);
        } else {
            return "";
        }
    }

    public static String randomNStr(int stringLength) {
        if (stringLength > 0) {
            return ran.nstring(stringLength, stringLength);
        } else {
            return "";
        }
    }

    public static String getCurrentTime() {
        return Constants.DATE_FORMAT.format(new java.util.Date());
    }

    public static String formattedDouble(double d) {
        String dS = "" + d;
        return dS.length() > 6 ? dS.substring(0, 6) : dS;
    }

    // TODO: TPCC-C 2.1.6: For non-uniform random number generation, the
    // constants for item id,
    // customer id and customer name are supposed to be selected ONCE and reused

    // We just hardcode one selection of parameters here, but we should generate
    // these each time.
    private static final int OL_I_ID_C = 7911; // in range [0, 8191]
    private static final int C_ID_C = 259; // in range [0, 1023]
    // NOTE: TPC-C 2.1.6.1 specifies that abs(C_LAST_LOAD_C - C_LAST_RUN_C) must
    // be within [65, 119]
    private static final int C_LAST_LOAD_C = 157; // in range [0, 255]
    private static final int C_LAST_RUN_C = 223; // in range [0, 255]

    public static int getItemID() {
        return nonUniformRandom(8191, OL_I_ID_C, 1, Constants.ITEM_COUNT);
    }

    public static int getCustomerID() {
        return nonUniformRandom(1023, C_ID_C, 1, Constants.CUST_PER_DIST);
    }

    public static String getLastName(int num) {
        return Constants.NAME_TOKENS[num / 100] + Constants.NAME_TOKENS[(num / 10) % 10] + Constants.NAME_TOKENS[num % 10];
    }

    public static String getNonUniformRandomLastNameForRun() {
        return getLastName(nonUniformRandom(255, C_LAST_RUN_C, 0, 999));
    }

    public static String getNonUniformRandomLastNameForLoad() {
        return getLastName(nonUniformRandom(255, C_LAST_LOAD_C, 0, 999));
    }

    public static int randomNumber(int min, int max) {
        return randomNumber(min, max, ThreadLocalRandom.current());
    }

    public static int randomNumber(int min, int max, Random random) {
        return (int) (random.nextDouble() * (max - min + 1) + min);
    }

    public static int nonUniformRandom(int A, int C, int min, int max) {
        return (((randomNumber(0, A) | randomNumber(min, max)) + C) % (max - min + 1)) + min;
    }

    public static int getRandomCount(int w_id, int c, int d) {
        Customer customer = new Customer(c, d, w_id, 0, 0, null, 0, 0, 0, 0, null, null, null, null, null, null, null,
                null, null, null, null);
        Random random = new Random(customer.hashCode());

        return randomNumber(5, 15, random);
    }

    public static String makeDataField() {
        int randPct = randomNumber(1, 100);
        int len = randomNumber(26, 50);
        String data;
        if (randPct > 10) {
            // 90% of time i/s_data isa random string of length [26 ... 50]
            data = randomStr(len);
        } else {
            // 10% of time i/s_data has "ORIGINAL" crammed somewhere in middle
            int startORIGINAL = randomNumber(2, (len - 8));
            data = randomStr(startORIGINAL - 1) + "ORIGINAL" + randomStr(len - startORIGINAL - 9);
        }

        return data;
    }
}
