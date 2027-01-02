const ONES = ["", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten", "eleven", "twelve",
    "thirteen", "fourteen", "fifteen", "sixteen", "seventeen", "eighteen", "nineteen"];
const TENS = ["", "", "twenty", "thirty", "forty", "fifty", "sixty", "seventy", "eighty", "ninety"];
const UNITS = [[1e7, "crore"], [1e5, "lakh"], [1e3, "thousand"], [100, "hundred"]];

const words = (n) => {
    for (const [size, name] of UNITS) {
        if (n < size) continue;
        const rest = n % size;
        return `${words(Math.floor(n / size))} ${name}` + (rest ? `${rest < 100 ? " and" : ""} ${words(rest)}` : "");
    }
    return n < 20 ? ONES[n] : TENS[Math.floor(n / 10)] + (n % 10 ? `-${ONES[n % 10]}` : "");
};

// The amount as a cheque would have it, so that a slipped digit shows.
export const amountInWords = (amount) => {
    const paise = Math.round(amount * 100);
    const small = paise % 100;
    return `Rupees ${words(Math.floor(paise / 100)) || "zero"}${small ? ` and ${words(small)} paise` : ""} only`;
};
