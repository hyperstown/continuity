import re
import sys


def rearrange(filename):
    with open(filename, 'r') as file:
        content = file.read()

    # Regex to find the blocks of code to rearrange
    pattern = re.compile(r'(putIndex\(new SimpleSubscriberInfo\(.*?\)\);)', re.DOTALL)
    blocks = pattern.findall(content)

    # Sort blocks based on the class names mentioned in SimpleSubscriberInfo instances
    sorted_blocks = sorted(blocks, key=lambda x: re.search(r'SimpleSubscriberInfo\((.*?),', x).group(1))

    # Replace the original blocks with the sorted blocks
    sorted_content = pattern.sub(lambda match: sorted_blocks.pop(0), content)

    with open(filename, 'w') as file:
        file.write(sorted_content)


rearrange(sys.argv[1])
