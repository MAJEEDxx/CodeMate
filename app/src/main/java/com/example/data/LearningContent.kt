package com.example.data

object LearningContent {

    val ideaPrompts: List<String> = listOf(
        "A colorful quiz app with score tracking",
        "A personal portfolio card with my photo",
        "A daily habit tracker with progress bar",
        "A tip calculator with dark glass style",
        "A Python number guessing game with hints",
        "A simple pomodoro focus timer web page",
    )

    val snippets: List<CodeSnippetTemplate> = listOf(
        CodeSnippetTemplate(
            id = "html_boilerplate",
            title = "HTML5 Page Boilerplate",
            description = "Clean responsive document structure with stylesheet & script links.",
            language = CodeLanguage.HTML,
            code = """<!DOCTYPE html>
<html lang="en">
<head>
  <meta charset="UTF-8">
  <meta name="viewport" content="width=device-width, initial-scale=1.0">
  <title>My Web App</title>
  <link rel="stylesheet" href="styles.css">
</head>
<body>
  <main class="container">
    <h1>Hello, World!</h1>
    <p>Start building your idea here.</p>
  </main>
  <script src="app.js"></script>
</body>
</html>""",
        ),
        CodeSnippetTemplate(
            id = "html_image_card",
            title = "Image Profile Card",
            description = "Card block ready for a gallery photo with alt text & caption.",
            language = CodeLanguage.HTML,
            code = """<article class="card">
  <img src="banner.jpg" alt="Featured photo" class="hero">
  <h2>Card Title</h2>
  <p>Short description of your photo or project.</p>
</article>""",
        ),
        CodeSnippetTemplate(
            id = "css_flexbox_center",
            title = "Flexbox Center Layout",
            description = "Centers a card vertically and horizontally across the screen.",
            language = CodeLanguage.CSS,
            code = """.wrapper {
  min-height: 100vh;
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 20px;
}""",
        ),
        CodeSnippetTemplate(
            id = "css_responsive_grid",
            title = "Responsive Card Grid",
            description = "Automatically wraps cards to fit phone or tablet width.",
            language = CodeLanguage.CSS,
            code = """.grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(220px, 1fr));
  gap: 16px;
}""",
        ),
        CodeSnippetTemplate(
            id = "js_click_handler",
            title = "Button Click Listener",
            description = "Wires up a button click to update page text dynamically.",
            language = CodeLanguage.JAVASCRIPT,
            code = """const btn = document.getElementById("myBtn");
const output = document.getElementById("output");

btn.addEventListener("click", () => {
  output.textContent = "Button clicked!";
  console.log("Clicked at", new Date().toLocaleTimeString());
});""",
        ),
        CodeSnippetTemplate(
            id = "js_fetch_json",
            title = "Async Fetch API",
            description = "Fetches JSON data safely with try/catch error handling.",
            language = CodeLanguage.JAVASCRIPT,
            code = """async function loadData(url) {
  try {
    const response = await fetch(url);
    if (!response.ok) throw new Error("Request failed");
    const data = await response.json();
    console.log(data);
    return data;
  } catch (err) {
    console.error("Error loading data:", err.message);
    return null;
  }
}""",
        ),
        CodeSnippetTemplate(
            id = "py_list_comp",
            title = "Python List Comprehension",
            description = "Filters and transforms a list in one clean Python expression.",
            language = CodeLanguage.PYTHON,
            code = """scores = [55, 82, 91, 67, 94, 73]
passing = [s for s in scores if s >= 70]
print("Passing scores:", passing)""",
        ),
        CodeSnippetTemplate(
            id = "py_class_template",
            title = "Python Class Starter",
            description = "Defines an object class with __init__ and a friendly method.",
            language = CodeLanguage.PYTHON,
            code = """class Student:
    def __init__(self, name: str, level: int = 1):
        self.name = name
        self.level = level

    def greet(self) -> str:
        return f"{self.name} is learning at level {self.level}!"


learner = Student("Maya", 2)
print(learner.greet())""",
        ),
    )

    val challenges: List<CodingChallenge> = listOf(
        CodingChallenge(
            key = "html_accessible_img",
            title = "Accessible Image Tag",
            difficulty = "Beginner",
            language = CodeLanguage.HTML,
            goal = "Fix the HTML image tag by adding a meaningful alt attribute and closing the paragraph tag.",
            starterFileName = "challenge_img.html",
            starterCode = """<!DOCTYPE html>
<html lang="en">
<body>
  <h1>My Photo Gallery</h1>
  <img src="banner.jpg">
  <p>My favorite coding setup
</body>
</html>""",
            hint = "Add alt=\"Coding setup\" inside <img> and close the paragraph with </p>.",
            requiredSubstrings = listOf("alt=", "</p>"),
        ),
        CodingChallenge(
            key = "css_fix_color",
            title = "Fix the CSS Card Style",
            difficulty = "Beginner",
            language = CodeLanguage.CSS,
            goal = "Fix the typo in 'colr' and add the missing semicolon after width: 100%.",
            starterFileName = "challenge_card.css",
            starterCode = """.card {
  width: 100%
  colr: #38bdf8;
  padding: 20px;
}""",
            hint = "Change colr to color and add a semicolon at the end of width: 100%;",
            requiredSubstrings = listOf("color:", "width: 100%;"),
        ),
        CodingChallenge(
            key = "js_greeting_func",
            title = "Fix the Greeting Function",
            difficulty = "Intermediate",
            language = CodeLanguage.JAVASCRIPT,
            goal = "Fix the 'funtion' and 'consoel' typos so greet() prints cleanly with zero errors.",
            starterFileName = "challenge_greet.js",
            starterCode = """funtion greet(name) {
  return "Hello, " + name + "!";
}

consoel.log(greet("CodeMate"));""",
            hint = "Spell 'function' and 'console' correctly.",
            requiredSubstrings = listOf("function greet", "console.log"),
        ),
        CodingChallenge(
            key = "py_average_fix",
            title = "Debug Python Average",
            difficulty = "Intermediate",
            language = CodeLanguage.PYTHON,
            goal = "Add the missing colon on def, use == in the if statement, fix retrun, and use parentheses with print().",
            starterFileName = "challenge_avg.py",
            starterCode = """def get_avg(nums)
    if len(nums) = 0:
        retrun 0
    return sum(nums) / len(nums)

print get_avg([80, 90, 100])""",
            hint = "Use def get_avg(nums):, if len(nums) == 0:, return 0, and print(...).",
            requiredSubstrings = listOf("def get_avg(nums):", "==", "return 0", "print("),
        ),
    )
}
