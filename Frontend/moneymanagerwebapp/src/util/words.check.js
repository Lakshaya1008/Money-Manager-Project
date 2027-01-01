// Run: node src/util/words.check.js
import assert from "node:assert/strict";
import {amountInWords} from "./words.js";

assert.equal(amountInWords(0.05), "Rupees zero and five paise only");
assert.equal(amountInWords(19), "Rupees nineteen only");
assert.equal(amountInWords(105), "Rupees one hundred and five only");
assert.equal(amountInWords(250.1), "Rupees two hundred and fifty and ten paise only");
assert.equal(amountInWords(12345678), "Rupees one crore twenty-three lakh forty-five thousand six hundred and seventy-eight only");
assert.equal(amountInWords(100000000000), "Rupees ten thousand crore only");
console.log("words check ok");
