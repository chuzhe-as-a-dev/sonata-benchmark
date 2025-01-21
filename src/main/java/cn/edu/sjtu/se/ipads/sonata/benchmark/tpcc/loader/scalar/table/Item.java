package cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.scalar.table;

import cn.edu.sjtu.se.ipads.sonata.benchmark.tpcc.loader.scalar.TpccUtil;
import com.scalar.db.api.Get;
import com.scalar.db.api.Put;
import com.scalar.db.io.Key;
import com.scalar.db.io.Value;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;

public class Item extends TpccRecord {

  public static final String TABLE_NAME = "item";
  public static final String COLUMN_PREFIX = "i_";
  public static final String KEY_ID = "i_id";
  public static final String KEY_NAME = "i_name";
  public static final String KEY_PRICE = "i_price";
  public static final String KEY_DATA = "i_data";
  public static final String KEY_IM_ID = "i_im_id";

  public static final int ITEMS = 100000;
  public static final int MIN_NAME = 14;
  public static final int MAX_NAME = 24;
  public static final int MIN_DATA = 26;
  public static final int MAX_DATA = 50;
  public static final int UNUSED_ID = 1;

  /**
   * Constructs a {@code Item} with data generation.
   *
   * @param itemId an item ID
   */
  public Item(int itemId) {
    partitionKeyMap = new LinkedHashMap<>();
    partitionKeyMap.put(KEY_ID, itemId);

    valueMap = new HashMap<>();
    valueMap.put(KEY_NAME, TpccUtil.randomAlphaString(MIN_NAME, MAX_NAME));
    valueMap.put(KEY_PRICE, TpccUtil.randomDouble(100, 1000, 100));
    valueMap.put(KEY_DATA, TpccUtil.getRandomStringWithOriginal(MIN_DATA, MAX_DATA, 10));
    valueMap.put(KEY_IM_ID, TpccUtil.randomInt(1, 10000));
  }

  /**
   * Creates a partition {@code Key}.
   *
   * @param itemId an item ID
   * @return a {@code Key} object
   */
  public static Key createPartitionKey(int itemId) {
    return new Key(KEY_ID, itemId);
  }

  /**
   * Creates a {@code Get} object.
   *
   * @param itemId an item ID
   * @return a {@code Get} object
   */
  public static Get createGet(int itemId) {
    Key partitionKey = createPartitionKey(itemId);
    return new Get(partitionKey).forTable(TABLE_NAME);
  }

  /**
   * Creates a {@code Put} object.
   *
   * @return a {@code Put} object
   */
  @Override
  public Put createPut() {
    Key partitionKey = createPartitionKey();
    ArrayList<Value<?>> values = createValues();
    return new Put(partitionKey).forTable(TABLE_NAME).withValues(values);
  }
}
